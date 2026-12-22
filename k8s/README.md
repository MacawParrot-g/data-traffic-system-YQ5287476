# Kubernetes (minikube) 部署说明

本目录是「以现有 `docker-compose.cicd.yml` 为基准」移植出来的单节点 minikube 部署清单。**前后端代码、`backend/Dockerfile`、`frontend/deploy/Dockerfile`、`nginx.conf` 均未改动**，仅新增本目录与根目录的 `Jenkinsfile.k8s`。原 `Jenkinsfile` / `docker-compose` 保持可用，两套部署方式互不影响。

## 1. 组件与副本数

| 组件 | 类型 | 副本 | 对外/服务端口 | 持久化 |
|------|------|------|----------------|--------|
| mysql | StatefulSet | 1 | Service `mysql` : **3305** → 容器 3306 | PVC 10Gi |
| redis | StatefulSet | 1 | Service `redis` : **6380** → 容器 6379 | PVC 2Gi |
| rabbitmq | StatefulSet | 1 | Service `rabbitmq` : 5672 / 15672 | PVC 2Gi |
| backend | Deployment | **2** | Service `backend` : 8082 | hostPath `/mnt/tds/{export,backup,pyscript}` + 空目录 logs |
| nginx | Deployment | 1 | **NodePort 19382** → 容器 19203 | 空目录 logs |

端口为什么这样映射：`backend/src/main/resources/application.yml` 硬编码了 `mysql:3305`、`redis:6380`、`rabbitmq:5672`，后端监听 8082，`nginx.conf` 反代 `backend:8082` 且监听 19203。为不改代码，我用 Service 名严格等于 `mysql/redis/rabbitmq/backend`，并用 Service 端口把「应用期望端口」映射到「容器实际端口」。

后端用 hostPath 而非 PVC，是因为要 **2 副本共享** export/backup 目录，而 minikube 默认 StorageClass 只支持 RWO（一个 PVC 不能同时挂给 2 个 Pod）；单节点场景 hostPath 可读写共享，且随节点持久。

## 2. 一次性准备：启动 minikube

`19382` 不在 Kubernetes 默认 NodePort 范围（30000-32767）内，**必须先扩展范围**再建集群，否则 apply nginx 会报 `nodePort ... is not in the range`：

```bash
bash k8s/minikube-start.sh
```

脚本已带 `--extra-config=apiserver.service-node-port-range=10000-40000`；`--cpus` 会按宿主机核数自动取（用 `nproc` 并与 4 取小，避免 `RSRC_INSUFFICIENT_CORES`），`--memory` 默认 8192MB、`--disk-size` 默认 40000MB，均可用环境变量 `CPUS / MEMORY / DISK` 覆盖。同时用 `--ports=19382:19382` 把 NodePort 发布到宿主机（minikube ≥ 1.33；旧版本会自动降级为不带 `--ports` 启动）。

## 3. 方式 A：Jenkins 自动部署（推荐）

- 在 Jenkins 新建 Pipeline，**Pipeline script from SCM**，Script Path 填 `Jenkinsfile.k8s`。
- 确认 Jenkins agent 的 PATH 里有 `docker`、`minikube`（本机**没有原生 `kubectl`**，流水线内部一律用 `minikube kubectl --` 调用），且 agent 用户能访问 minikube 的 docker 上下文。
- 直接复用现有 7 个全局凭证（无需新建）：
  `tds-mysql-root-pwd / tds-mysql-user / tds-mysql-user-pwd / tds-rabbitmq-user / tds-rabbitmq-pwd / tds-upstream-base-url / tds-deepseek-api-key`。
- 流水线会：构建镜像 → `minikube image load` → 用凭证生成 `tds-secrets` → 按序 apply → 等 rollout → 打印访问地址。

## 4. 方式 B：手动部署

```bash
bash k8s/minikube-start.sh
KCTL="minikube kubectl --"   # 本机无原生 kubectl，统一走 minikube

# 1) 填好密钥（复制模板，替换 CHANGEME，勿提交回仓库）
cp k8s/02-secrets.example.yaml k8s/secrets.local.yaml   # 编辑后使用
$KCTL apply -f k8s/00-namespace.yaml
$KCTL apply -f k8s/secrets.local.yaml
$KCTL apply -f k8s/01-configmap.yaml

# 2) 构建并导入自定义镜像（本机 docker 已有 mvn/npm 产物时）
( cd backend && mvn clean package -DskipTests && docker build -t myapp-backend:dev . )
( cd frontend && npm install && npm run build && docker build -t tds-nginx:dev -f deploy/Dockerfile . )
minikube image load myapp-backend:dev
minikube image load tds-nginx:dev

# 3) 部署工作负载（清单里默认 tag 就是 :dev）
$KCTL apply -f k8s/10-mysql.yaml -f k8s/20-redis.yaml -f k8s/30-rabbitmq.yaml \
              -f k8s/40-backend.yaml -f k8s/50-nginx.yaml

$KCTL -n traffic-data-system get pods -o wide
```

## 5. 访问（把 19382 暴露到宿主机 / 局域网）

docker driver **默认不会把 NodePort 自动发布到宿主机**，所以有三种方式，按适用场景选：

- 首选（minikube ≥ 1.32）：`minikube-start.sh` 已带 `--ports=19382:19382`，集群重建后宿主机与局域网可直接访问 `http://<服务器IP>:19382`。取节点 IP 用 `minikube ip`。若你的集群是在加这个参数之前建的，需要 `minikube delete -p minikube` 后重跑 `bash k8s/minikube-start.sh` 才生效。
- 版本较旧不支持 `--ports`：安装常驻转发单元（把宿主机 `0.0.0.0:19382` 转到集群内 `svc/nginx:19203`）：
  ```bash
  sudo cp k8s/tds-nodeport-forward.service /etc/systemd/system/
  sudo systemctl daemon-reload && sudo systemctl enable --now tds-nodeport-forward
  ```
- 临时调试：`minikube kubectl -- -n traffic-data-system port-forward --address 0.0.0.0 svc/nginx 19382:19203` 后访问 `http://<服务器IP>:19382`。

> 本机没有原生 `kubectl`，一律用 `minikube kubectl --`。若你希望仍能手敲 `kubectl`，可装兼容垫片：`sudo install -m 0755 k8s/kubectl-shim.sh /usr/local/bin/kubectl`。

## 6. 验证与排障

```bash
KCTL="minikube kubectl --"
$KCTL -n traffic-data-system get deploy,sts,svc,pvc,pods
$KCTL -n traffic-data-system describe pod <pod>          # 看事件
$KCTL -n traffic-data-system logs deploy/backend --tail=100
$KCTL -n traffic-data-system exec -it sts/mysql -- mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "show databases;"
```

## 7. 重要提醒：别再让 Jenkins 清掉 minikube（呼应你上次的问题）

- minikube 集群的全部状态（含控制面 `/etc/kubernetes/manifests`、证书、etcd 数据）都在**名为 profile 的 docker 容器内**。任何 `docker container prune`、`docker rm`、`minikube delete` 都会让集群/manifest 消失，重启后表现为「新建了一个空集群」。
- 因此 `Jenkinsfile.k8s` 的 `post` 里**只做按镜像名精确删除**，绝不写 `docker container/image/volume prune`，也不 `cleanWs()`。请把这条约束也带到任何其它会跑在同一 docker 守护进程上的流水线里。
- PVC 数据落在 minikube 节点内，同样依赖节点容器不被删除才持久。

## 8. pyscript（可选）

后端镜像未打包 `backend/sc`，靠运行时挂载 `/opt/pyscript/sc` 提供 Python 脚本与 `requirements.txt`（见 `backend/docker-entrypoint.sh`）。清空挂载后端仍可正常启动，仅 Python 脚本功能降级。若需要这些脚本，部署后播种到节点：

```bash
minikube cp backend/sc minikube:/mnt/tds/pyscript/sc
minikube kubectl -- -n traffic-data-system rollout restart deploy/backend
```

## 9. 回滚 / 卸载

```bash
KCTL="minikube kubectl --"
$KCTL -n traffic-data-system rollout undo deployment/backend
$KCTL delete -f k8s/50-nginx.yaml -f k8s/40-backend.yaml -f k8s/30-rabbitmq.yaml \
               -f k8s/20-redis.yaml -f k8s/10-mysql.yaml --wait=false
# 彻底删除命名空间（含 PVC 数据）：
$KCTL delete namespace traffic-data-system
```
