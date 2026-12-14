#!/usr/bin/env bash
# ============================================================================
# minikube 启动脚本（适配本项目：64G 硬盘 / 17G 内存主机）
#
# 关键点（否则会踩你之前"重启后 manifest 消失 / NodePort 起不来"的坑）：
#   1. --extra-config=apiserver.service-node-port-range=10000-40000
#      默认 NodePort 范围是 30000-32767，本项目的 19382 不在其中，必须扩展。
#   2. 用固定 --profile 且不要把它交给任何 `docker container prune` / `docker rm`。
#      minikube 集群状态(含 /etc/kubernetes/manifests)保存在名为该 profile 的容器里，
#      一旦容器被删 = 整个集群丢失。
#   3. 数据盘充足时给足 --disk / --memory / --cpus，避免调度 NotEnoughResource。
#
# 使用：bash k8s/minikube-start.sh
# ============================================================================
set -euo pipefail

PROFILE="${PROFILE:-minikube}"
DRIVER="${DRIVER:-docker}"   # 单机部署推荐 docker driver
# 本机没有原生 kubectl，统一通过 `minikube kubectl --` 调用
KCTL="minikube kubectl --"

# minikube 家目录：默认走 /opt/minikube-home，避免 Jenkins agent 的 /var/jenkins_home 不存在导致 HOST_HOME_MKDIR
export MINIKUBE_HOME="${MINIKUBE_HOME:-/opt/minikube-home}"
if ! mkdir -p "${MINIKUBE_HOME}" 2>/dev/null || [ ! -w "${MINIKUBE_HOME}" ]; then
  export MINIKUBE_HOME="${HOME:-/tmp}/.minikube-home"
  mkdir -p "${MINIKUBE_HOME}"
fi
echo ">>> MINIKUBE_HOME=${MINIKUBE_HOME}"

# 资源分配：minikube 不允许 --cpus 超过宿主机核数，否则 RSRC_INSUFFICIENT_CORES。
# 自动取宿主机核数并与 4 取小（留余量给 Jenkins/docker/系统），可用 CPUS/MEMORY/DISK 环境变量覆盖。
HOST_CPU="$(nproc 2>/dev/null || echo 2)"
CPUS="${CPUS:-$([ "${HOST_CPU}" -gt 4 ] && echo 4 || echo "${HOST_CPU}")}"
MEMORY="${MEMORY:-8192}"
DISK="${DISK:-40000}"
echo ">>> 本次分配：--cpus=${CPUS} (宿主机 ${HOST_CPU} 核) --memory=${MEMORY}MB --disk-size=${DISK}MB"

echo ">>> 若同名集群已存在，先看状态："
minikube status -p "${PROFILE}" 2>/dev/null || echo "(尚未创建)"

# 预拉 kicbase 基础镜像：minikube 默认把"拉镜像+起容器+等 sshd"整个塞进 360s 超时里，
# 国内直连 gcr.io 慢就会 DRV_CREATE_TIMEOUT。先手动 pull，start 阶段就能秒过。
BASE_IMAGE="${BASE_IMAGE:-gcr.io/k8s-minikube/kicbase:v0.0.50}"
MINIKUBE_TIMEOUT="${MINIKUBE_TIMEOUT:-15m0s}"
echo ">>> 预拉基础镜像 ${BASE_IMAGE}（可能耗时较久，失败也不阻塞后续）"
docker pull "${BASE_IMAGE}" || echo "  (pull 失败，若已配 registry mirror 或已有本地镜像可忽略)"

echo ">>> 启动/复用 minikube（已带 NodePort 范围扩展 + 19382 端口发布）"
# 若集群已存在，start 会沿用原有 extra-config；如需改范围需 delete 后重建。
# --ports 需 minikube >= 1.33；旧版本不认识该 flag 会报错，届时降级为不带 --ports 并提示改用 systemd 转发。
if ! minikube start \
  -p "${PROFILE}" \
  --driver="${DRIVER}" \
  --cpus="${CPUS}" \
  --memory="${MEMORY}" \
  --disk-size="${DISK}" \
  --kubernetes-version=stable \
  --extra-config=apiserver.service-node-port-range=10000-40000 \
  --ports=19382:19382 \
  --base-image="${BASE_IMAGE}" \
  --timeout="${MINIKUBE_TIMEOUT}" \
  --insecure-registry="" ; then
    echo ">>> 带 --ports 启动失败，重试不带 --ports（若为资源/其它原因，请对照上面 minikube 的原始报错）"
    minikube start \
      -p "${PROFILE}" \
      --driver="${DRIVER}" \
      --cpus="${CPUS}" \
      --memory="${MEMORY}" \
      --disk-size="${DISK}" \
      --kubernetes-version=stable \
      --extra-config=apiserver.service-node-port-range=10000-40000 \
      --base-image="${BASE_IMAGE}" \
      --timeout="${MINIKUBE_TIMEOUT}" \
      --insecure-registry="" || {
        echo "!!! 启动失败。若此前已用默认 NodePort 范围建过集群，请执行："
        echo "    minikube delete -p ${PROFILE}  然后重跑本脚本"
        exit 1
      }
    echo "提示：已用不带 --ports 的方式启动。若 http://<服务器IP>:19382 访问不通（多为 minikube < 1.33 不支持 --ports），"
    echo "      请安装常驻转发单元： sudo cp k8s/tds-nodeport-forward.service /etc/systemd/system/ \\"
    echo "        sudo systemctl daemon-reload && sudo systemctl enable --now tds-nodeport-forward"
fi

echo ">>> 启用常用 addon（可选，metrics-server 便于 kubectl top）"
minikube addons enable metrics-server -p "${PROFILE}" || true

echo ">>> 节点资源与存储类："
${KCTL} get nodes -o wide
${KCTL} get storageclass

cat <<'EOF'
>>> 完成。访问入口将在部署后为：  http://<minikube-ip>:19382
    取 IP： minikube ip  或  minikube kubectl -- get nodes -o jsonpath='{.items[0].status.addresses[?(@.type=="InternalIP")].address}'
    docker driver 下若本机访问不到 19382，执行： minikube tunnel  或  minikube kubectl -- port-forward -n traffic-data-system svc/nginx 19382:19203
EOF
