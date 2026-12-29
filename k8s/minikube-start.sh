#!/usr/bin/env bash
# ============================================================================
# minikube 启动脚本 —— TDM 单机 Kubernetes（适配本项目 64G 硬盘 / 17G 内存主机）
#
# 端口约定（完整对照表见 k8s/README.md）：
#   宿主机已被 docker-compose 等容器占用（不可再用）：
#     3000(grafana) 5672/15672(rabbitmq) 6913(prometheus) 8082(backend)
#     9178(cadvisor) 10517(jenkins) 13306(mysql) 16379(redis) 19203(nginx)
#   K8s 唯一对外入口：
#     宿主机 30080 -> minikube 节点 NodePort 30080 -> svc/nginx:19203
#   30080 位于 K8s 默认 NodePort 范围(30000-32767)内且未被占用，
#   因此无需再传 --extra-config=apiserver.service-node-port-range 扩展端口范围；
#   mysql / redis / rabbitmq / backend 仅集群内 ClusterIP，不占用任何宿主机端口。
#
# 关键注意点（否则会踩"重启后 manifest 消失 / NodePort 起不来"的坑）：
#   1. 用固定 --profile，绝不要把 minikube 容器交给 `docker container prune` / `docker rm`。
#      minikube 集群状态(含 /etc/kubernetes/manifests)保存在名为该 profile 的容器里，
#      一旦容器被删 = 整个集群丢失。
#   2. 数据盘/内存/CPU 给足，避免调度 NotEnoughResource。
#   3. 如需更换对外端口：同时修改本脚本 NODE_PORT 与 k8s/50-nginx.yaml 的 nodePort。
#
# 使用：bash k8s/minikube-start.sh
# ============================================================================
set -euo pipefail

PROFILE="${PROFILE:-minikube}"
DRIVER="${DRIVER:-docker}"
NODE_PORT="${NODE_PORT:-30080}"
# 本机没有原生 kubectl，统一通过 `minikube kubectl --` 调用
KCTL="minikube kubectl --"

# minikube 家目录：默认走 /opt/minikube-home，避免 Jenkins agent 的 /var/jenkins_home 不存在导致 HOST_HOME_MKDIR
export MINIKUBE_HOME="${MINIKUBE_HOME:-/opt/minikube-home}"
if ! mkdir -p "${MINIKUBE_HOME}" 2>/dev/null || [ ! -w "${MINIKUBE_HOME}" ]; then
  export MINIKUBE_HOME="${HOME:-/tmp}/.minikube-home"
  mkdir -p "${MINIKUBE_HOME}"
fi
echo ">>> MINIKUBE_HOME=${MINIKUBE_HOME}"

# ---------- 运行环境预检：必须在「宿主机」或 host 网络的容器内执行 ----------
# minikube docker 驱动会把节点容器（名为 ${PROFILE} 的 Docker 容器）的 SSH(22)/apiserver(8443)
# 等端口发布到宿主机 127.0.0.1 的随机端口，随后 CLI 通过 127.0.0.1:<port> 去 SSH 做 provision。
# 如果本脚本跑在 bridge 网络的容器里（例如没开 host 网络的 jenkins-tdm），容器内的 127.0.0.1
# 是它自己的回环，会一直 connection refused，重试约 22 分钟才报 GUEST_PROVISION。这里提前快速失败。
if [ -f /.dockerenv ]; then
  SELF_NETMODE="$(command -v docker >/dev/null 2>&1 && docker inspect -f '{{.HostConfig.NetworkMode}}' "${HOSTNAME:-}" 2>/dev/null || true)"
  SELF_IS_HOST_NET=0
  if [ "${SELF_NETMODE}" = "host" ]; then
    SELF_IS_HOST_NET=1
  elif [ -z "${SELF_NETMODE}" ]; then
    # host 网络下 Docker 不允许自定义 hostname，容器内 HOSTNAME 是宿主机名、inspect 不到自己；
    # 此时用网络接口特征兜底：host 网络能看到宿主的 docker0 / br-xxx / veth 接口，普通 bridge 容器只有 lo + eth0。
    if ls /sys/class/net 2>/dev/null | grep -Eq '^(docker0|br-[0-9a-f]+|veth)'; then
      SELF_IS_HOST_NET=1
    fi
  fi
  if [ "${SELF_IS_HOST_NET}" != "1" ]; then
    echo "!!! 检测到当前环境是 Docker 容器且不是 host 网络（网络模式：${SELF_NETMODE:-未知}），minikube docker 驱动无法完成节点 SSH provision。"
    echo "    现象：宿主机 ss -ltnp 能看到 127.0.0.1:<随机端口> 在 LISTEN，但流水线里反复 dial tcp 127.0.0.1:<端口>: connect: connection refused。"
    echo "    修复：给 Jenkins 容器加 network_mode: host，去掉 ports 映射和自定义 hostname，改 JENKINS_OPTS=--httpPort=10517 后重建容器，"
    echo "          然后清掉旧的半成品节点容器（docker rm -f ${PROFILE}）再重新执行本脚本。详见 k8s/README.md 第 2.2 节。"
    exit 1
  fi
fi

# ---------- 宿主机端口预检：NODE_PORT 必须空闲（或已由当前 minikube 节点容器持有） ----------
port_busy() {
  local p="$1"
  if command -v ss >/dev/null 2>&1; then
    ss -ltn 2>/dev/null | awk 'NR>1 {print $4}' | grep -Eq "[:.]${p}$" && return 0
  elif command -v netstat >/dev/null 2>&1; then
    netstat -ltn 2>/dev/null | awk 'NR>2 {print $4}' | grep -Eq "[:.]${p}$" && return 0
  fi
  return 1
}

if port_busy "${NODE_PORT}"; then
  if command -v docker >/dev/null 2>&1 && docker port "${PROFILE}" 2>/dev/null | grep -Eq -- "-> .*:${NODE_PORT}$"; then
    echo ">>> 宿主机端口 ${NODE_PORT} 已由 minikube 节点容器发布，继续复用"
  else
    echo "!!! 宿主机端口 ${NODE_PORT} 已被其它进程占用，拒绝启动以避免端口冲突。"
    echo "    排查：ss -ltnp | grep ${NODE_PORT}   （或 docker ps --format '{{.Names}} {{.Ports}}'）"
    echo "    若确需换端口：同时修改本脚本 NODE_PORT 与 k8s/50-nginx.yaml 的 nodePort（须在 30000-32767 且空闲）"
    exit 1
  fi
fi

# ---------- 资源分配 ----------
# minikube 不允许 --cpus 超过宿主机核数，否则 RSRC_INSUFFICIENT_CORES。
# 自动取宿主机核数并与 4 取小（留余量给 Jenkins/docker/系统），可用 CPUS/MEMORY/DISK 环境变量覆盖。
HOST_CPU="$(nproc 2>/dev/null || echo 2)"
CPUS="${CPUS:-$([ "${HOST_CPU}" -gt 4 ] && echo 4 || echo "${HOST_CPU}")}"
MEMORY="${MEMORY:-8192}"
DISK="${DISK:-40000}"
echo ">>> 本次分配：--cpus=${CPUS} (宿主机 ${HOST_CPU} 核) --memory=${MEMORY}MB --disk-size=${DISK}MB"

echo ">>> 若同名集群已存在，先看状态："
minikube status -p "${PROFILE}" 2>/dev/null || echo "(尚未创建)"

# 国内镜像源：默认 cn（kicbase 与控制面镜像走阿里云），避免国内直连 gcr.io/registry.k8s.io 过慢。
# 如需关闭：显式传空环境变量，例如 `IMAGE_MIRROR_COUNTRY= bash k8s/minikube-start.sh`。
IMAGE_MIRROR_COUNTRY="${IMAGE_MIRROR_COUNTRY-cn}"
# 基础镜像：默认用已缓存的这张；本地已存在则不再访问远端 registry（docker pull 卡住会拖垮启动窗口）。
BASE_IMAGE="${BASE_IMAGE:-gcr.io/k8s-minikube/kicbase:v0.0.50}"
if docker image inspect "${BASE_IMAGE}" >/dev/null 2>&1; then
  echo ">>> 本地已有基础镜像 ${BASE_IMAGE}，跳过预拉"
else
  echo ">>> 预拉基础镜像 ${BASE_IMAGE}（失败也不阻塞）"
  docker pull "${BASE_IMAGE}" || echo "  (pull 失败，本地已有镜像可忽略)"
fi

# 组装公共启动参数（不再需要扩展 apiserver NodePort 范围）
COMMON_ARGS=(
  -p "${PROFILE}"
  --driver="${DRIVER}"
  --cpus="${CPUS}"
  --memory="${MEMORY}"
  --disk-size="${DISK}"
  --kubernetes-version=stable
  --insecure-registry=""
)
[ -n "${IMAGE_MIRROR_COUNTRY}" ] && COMMON_ARGS+=( --image-mirror-country="${IMAGE_MIRROR_COUNTRY}" )
[ -n "${BASE_IMAGE}" ] && COMMON_ARGS+=( --base-image="${BASE_IMAGE}" )

echo ">>> 启动/复用 minikube（发布宿主机端口 ${NODE_PORT} -> minikube 节点 ${NODE_PORT}）"
# --ports 需 minikube >= 1.32/1.33；旧版本不认识该 flag 会报错，届时降级为不带 --ports 并提示改用 systemd 转发。
if ! minikube start "${COMMON_ARGS[@]}" --ports="${NODE_PORT}:${NODE_PORT}"; then
    echo ">>> 带 --ports 启动失败，重试不带 --ports（若为资源/其它原因，请对照上面 minikube 的原始报错）"
    minikube start "${COMMON_ARGS[@]}" || {
        echo "!!! 启动失败。请对照上方 minikube 原始报错排查。"
        exit 1
      }
    echo "提示：已用不带 --ports 的方式启动。若 http://<服务器IP>:${NODE_PORT} 访问不通（多为旧版 minikube 不支持 --ports），"
    echo "      请安装常驻转发单元： sudo cp k8s/tds-nodeport-forward.service /etc/systemd/system/ \\"
    echo "        sudo systemctl daemon-reload && sudo systemctl enable --now tds-nodeport-forward"
fi

echo ">>> 节点容器端口映射（应包含 ${NODE_PORT}；已有旧集群可能仍只映射旧端口 19382）："
docker port "${PROFILE}" 2>/dev/null | grep -E "(^|[:.])${NODE_PORT}(/|$)" || \
  echo "  (未发现 ${NODE_PORT} 映射：旧集群/旧版 minikube 请用 k8s/tds-nodeport-forward.service 兜底，或重建集群，见 k8s/README.md)"

echo ">>> 启用常用 addon（metrics-server 便于 kubectl top）"
minikube addons enable metrics-server -p "${PROFILE}" || true

echo ">>> 节点资源与存储类："
${KCTL} get nodes -o wide
${KCTL} get storageclass

cat <<EOF
>>> 完成。部署后的访问入口：  http://<服务器IP>:${NODE_PORT}
    取 IP： minikube ip -p ${PROFILE}  或  ${KCTL} get nodes -o jsonpath='{.items[0].status.addresses[?(@.type=="InternalIP")].address}'
    Linux 宿主机也可通过 minikube 节点 IP 访问： http://<minikube-ip>:${NODE_PORT}
    注意：宿主机 19203/8082/13306/16379/5672/15672 等端口已被 docker-compose 容器占用，
          k8s 内部服务不要用这些端口做 port-forward（README 第 6 节给了不冲突的本地端口示例）。
EOF
