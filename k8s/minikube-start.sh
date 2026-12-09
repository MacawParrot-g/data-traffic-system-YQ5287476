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

echo ">>> 若同名集群已存在，先看状态："
minikube status -p "${PROFILE}" 2>/dev/null || echo "(尚未创建)"

echo ">>> 启动/复用 minikube（已带 NodePort 范围扩展 + 19382 端口发布）"
# 若集群已存在，start 会沿用原有 extra-config；如需改范围需 delete 后重建。
# --ports 需 minikube >= 1.33；旧版本不认识该 flag 会报错，届时降级为不带 --ports 并提示改用 systemd 转发。
if ! minikube start \
  -p "${PROFILE}" \
  --driver="${DRIVER}" \
  --cpus=6 \
  --memory=12288 \
  --disk-size=40000 \
  --kubernetes-version=stable \
  --extra-config=apiserver.service-node-port-range=10000-40000 \
  --ports=19382:19382 \
  --insecure-registry="" ; then
    echo ">>> 带 --ports 启动失败（可能 minikube < 1.33 不支持），尝试不带 --ports 启动..."
    minikube start \
      -p "${PROFILE}" \
      --driver="${DRIVER}" \
      --cpus=6 \
      --memory=12288 \
      --disk-size=40000 \
      --kubernetes-version=stable \
      --extra-config=apiserver.service-node-port-range=10000-40000 \
      --insecure-registry="" || {
        echo "!!! 启动失败。若此前已用默认 NodePort 范围建过集群，请执行："
        echo "    minikube delete -p ${PROFILE}  然后重跑本脚本"
        exit 1
      }
    echo "提示：此 minikube 版本不支持 --ports，宿主机/局域网无法直接访问 19382。"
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
