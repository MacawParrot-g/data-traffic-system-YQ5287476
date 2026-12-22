#!/bin/sh
# ============================================================================
# 可选：kubectl 兼容垫片
# 本机没有原生 kubectl，但你可能已经习惯了直接敲 `kubectl ...`
# （或某些第三方脚本 / IDE 插件写死了 `kubectl`）。
#
# 安装（需要 root）：
#   sudo install -m 0755 k8s/kubectl-shim.sh /usr/local/bin/kubectl
# 之后 `kubectl get pods` 实际会执行 `minikube kubectl -- get pods`。
#
# 注意：这只转发到 minikube 当前 context；若你有多个 profile，
# 先 `minikube profile <name>` 切默认，或继续显式用 `minikube kubectl --`。
# ============================================================================
exec minikube kubectl -- "$@"
