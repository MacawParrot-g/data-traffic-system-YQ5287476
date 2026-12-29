# Kubernetes (minikube) 部署说明

本目录是以 `docker-compose.cicd.yml` 为基准、面向前后端代码零改动的单节点 minikube 部署清单。**前后端代码、`backend/Dockerfile`、`frontend/deploy/Dockerfile`、`nginx.conf` 均未改动**。原 `Jenkinsfile` / `docker-compose` 保持可用，两套部署方式可以同时运行在同一台服务器上（端口已错开）。

> 本机没有原生 `kubectl`，下文统一使用 `minikube kubectl --`（可简写为 `KCTL="minikube kubectl --"`）。

## 1. 端口规划（已对照服务器 `docker ps` 占用情况，零冲突）

### 1.1 服务器上已占用的宿主机端口（docker-compose / CI 容器）

| 容器 | 宿主机端口 | 容器内端口 | k8s 清单是否使用该宿主机端口 |
|------|-----------|-----------|------------------------------|
| tds-nginx | **19203** | 19203 | 否（nginx 仅在集群内 19203，对外走 30080） |
| tds-backend | **8082** | 8082 | 否（backend 仅 ClusterIP 8082） |
| tds-mysql | **13306** | 3305 | 否（mysql 仅 ClusterIP 3305） |
| tds-redis | **16379** | 6380 | 否（redis 仅 ClusterIP 6380） |
| tds-rabbitmq | **5672 / 15672** | 5672 / 15672 | 否（rabbitmq 仅 ClusterIP 5672/15672） |
| jenkins-tdm | **10517** | 8085（8080/8082/50000 未发布） | 否 |
| prometheus | **6913** | 9090 | 否 |
| grafana | **3000** | 3000 | 否 |
| cadvisor | **9178** | 8080 | 否 |
| deepseek-chat | — | — | 否 |

已占用宿主机端口汇总：`3000, 5672, 6913, 8082, 9178, 10517, 13306, 15672, 16379, 19203`。

### 1.2 Kubernetes 侧端口映射

| 组件 | 类型 | 副本 | 集群内 Service | 容器端口 | 宿主机端口 | 持久化 |
|------|------|------|----------------|----------|-----------|--------|
| mysql | StatefulSet | 1 | `mysql:3305`（headless `mysql-headless:3306`） | 3306 | 无 | PVC 10Gi |
| redis | StatefulSet | 1 | `redis:6380`（headless `redis-headless:6379`） | 6379 | 无 | PVC 2Gi |
| rabbitmq | StatefulSet | 1 | `rabbitmq:5672 / 15672`（headless 同名端口） | 5672 / 15672 | 无 | PVC 2Gi |
| backend | Deployment | 2 | `backend:8082` | 8082 | 无 | hostPath `/mnt/tds/{export,backup,pyscript}` + emptyDir logs |
| nginx | Deployment | 1 | `nginx:19203`（NodePort） | 19203 | **30080**（`--ports=30080:30080`） | emptyDir logs |

**唯一对外入口：`http://<服务器IP>:30080`**，请求链路：`宿主机:30080 → minikube 节点 NodePort 30080 → svc/nginx:19203 → backend:8082`。

为什么选 30080：

- 不在上述已占用端口列表中；
- 位于 K8s 默认 NodePort 范围 `30000-32767` 内，**不需要**再用 `--extra-config=apiserver.service-node-port-range=...` 扩展 apiserver 范围（旧版清单用的 19382 需要扩展，已废弃）；
- 所有业务容器端口（19203/8082/3305/6380/5672/15672）只存在于集群内部网络，不会绑定宿主机，因此不会和 docker-compose 的同名端口冲突。

端口为什么这样映射：`backend/src/main/resources/application.yml` 硬编码了 `mysql:3305`、`redis:6380`、`rabbitmq:5672` 和 `server.port: 8082`，`nginx.conf` 监听 19203 且反代 `backend:8082`。为不改代码，Service 名严格等于 `mysql/redis/rabbitmq/backend`，并用 Service 端口把「应用期望端口」映射到「容器实际端口」。

> 注意：k8s 内的 MySQL 按容器默认 3306 监听，由 Service `mysql` 做 3305→3306 转换；与 docker-compose 里 `my.cnf` 把容器端口改成 3305 的做法不同，但应用侧看到的始终是 `mysql:3305`。

后端用 hostPath 而非 PVC，是因为 2 副本需共享 export/backup 目录，而 minikube 默认 StorageClass 只支持 RWO（一个 PVC 不能同时挂给 2 个 Pod）；单节点下 hostPath 可读写共享且随节点持久（路径位于 minikube 节点容器内部）。

## 2. 一次性准备：启动 minikube

```bash
bash k8s/minikube-start.sh
```

脚本行为：

- 预检宿主机 `30080` 是否空闲（若已被非 minikube 进程占用会直接拒绝启动）；
- 不传 `--extra-config`，使用默认 NodePort 范围；
- 以 `--ports=30080:30080` 把 NodePort 发布到宿主机（需 minikube 支持 `--ports`，旧版本脚本会自动降级重试并提示改用 systemd 转发）；
- `--cpus` 自动取 `min(宿主机核数, 4)`，`--memory` 默认 8192MB，`--disk-size` 默认 40000MB，可用环境变量 `CPUS / MEMORY / DISK` 覆盖；
- 默认使用国内镜像源（`--image-mirror-country=cn`，控制面镜像走阿里云）；如需关闭：`IMAGE_MIRROR_COUNTRY= bash k8s/minikube-start.sh`；
- 本地已存在基础镜像（如 `gcr.io/k8s-minikube/kicbase:v0.0.50`）时脚本跳过 `docker pull`，避免国内访问 gcr.io 过慢拖垮 provision 等待窗口。

### 2.1 已存在旧集群（之前用 19382 / 扩展端口范围的版本）的迁移

- 新清单的 `50-nginx.yaml` 把 `nodePort` 从 19382 改为 30080，直接 `apply` 即可更新 Service（30080 同样在旧集群扩展后的 10000-40000 范围内，不冲突）。
- 但旧 minikube 节点容器可能没有 `30080:30080` 的 docker 端口映射。先检查 `docker port minikube | grep 30080`：
  - 有输出：重启 nginx Service/Pod 后直接访问 `http://<服务器IP>:30080`；
  - 无输出且不想重建集群（重建会清空 PVC 数据）：安装 `k8s/tds-nodeport-forward.service` 做宿主机端口转发（见第 6 节），**不要**同时启用 `--ports`；
  - 可以接受重建集群：`minikube delete -p minikube` 后重跑 `bash k8s/minikube-start.sh`（会丢失 k8s 内的 PVC 数据）。

### 2.2 Jenkins 跑在 Docker 容器里时：必须使用 host 网络（否则必现 GUEST_PROVISION）

**现象**：流水线在 `2. 环境自检` 卡约 22 分钟（两段各约 11 分钟静默），最后报：

```
StartHost failed, but will try again: provision: Temporary Error: NewSession: new client: ... dial tcp 127.0.0.1:32773: connect: connection refused
Exiting due to GUEST_PROVISION: error provisioning guest: Failed to start host: ...
```

但在宿主机上 `ss -ltnp | grep 32773` 明明能看到 `127.0.0.1:32773` 在 LISTEN，`docker ps` 里 `minikube` 容器也是 `Up`、`docker logs minikube` 里 `ssh.service` 也已启动。日志里那句 `* Pulling base image v0.0.51 ...` 只是提示，11 分钟静默是 minikube 在反复重试 SSH，不是拉镜像慢。

**原因**：docker 驱动下 minikube 节点就是名为 `minikube` 的 Docker 容器，minikube CLI 会把它的 SSH(22)、apiserver(8443) 等端口发布到**宿主机**的 `127.0.0.1:<随机端口>`，然后 CLI 自己连 `127.0.0.1:<端口>` 做 provision。`jenkins-tdm` 默认是 compose 的 bridge 网络，容器里的 `127.0.0.1` 是**容器自己的回环**，不是宿主机回环，所以必然 `connection refused`。同理，即使在宿主机手动把集群起好了，bridge 网络里的 Jenkins 跑 `minikube kubectl -- get nodes`（apiserver 同样在宿主机 `127.0.0.1:<随机端口>`）、`minikube image load`（走 SSH）也都会失败。

**验证**（把端口换成 `docker port minikube 22` 查到的实际值）：

```bash
docker inspect jenkins-tdm --format 'network={{.HostConfig.NetworkMode}}'          # 不是 host 就是问题根源
# 宿主机上应该通：
timeout 2 bash -c 'echo > /dev/tcp/127.0.0.1/32773' && echo host-open
# Jenkins 容器内必然 refused：
docker exec jenkins-tdm bash -c 'timeout 2 bash -c "echo > /dev/tcp/127.0.0.1/32773"; echo rc=$?'
```

**修复**：把 `jenkins-tdm` 改成 host 网络后重建（只动网络与端口，其余挂载/`group_add`/命名卷原样保留）：

```yaml
services:
  jenkins:
    container_name: jenkins-tdm
    image: <你原来的 Jenkins 镜像>
    restart: unless-stopped
    network_mode: host            # ★ 新增：容器内 127.0.0.1 就是宿主机回环
    # hostname: jenkins-tdm       # ★ 删除：host 网络下 Docker 不允许自定义 hostname，会报 conflicting options: hostname and the network mode
    environment:
      JENKINS_OPTS: "--httpPort=10517"   # ★ 原 8085（或 command 里的端口）改成 10517，访问地址仍是 http://<服务器IP>:10517
      MINIKUBE_HOME: /opt/minikube-home  # ★ 与 Jenkinsfile.k8s / minikube-start.sh 保持一致
    # ports:                      # ★ 删除整段 10517:8085 映射（host 网络下无效，也不该再写）
    group_add:
      - "<宿主 docker 组真实 GID>"  # 保留原来的写法
    volumes:
      - jenkins_tdm_home:/var/jenkins_home
      - jenkins_tdm_minikube_home:/opt/minikube-home   # ★ 必须挂在 /opt/minikube-home（MINIKUBE_HOME），不是 ~/.minikube
      - /var/run/docker.sock:/var/run/docker.sock
      # ...其余挂载（部署目录、/opt/jenkins-cache 等）原样保留
volumes:
  jenkins_tdm_home:
  jenkins_tdm_minikube_home:
```

如果是 `docker run` 启动的：加 `--network host`，去掉 `-p 10517:8085` 和 `--hostname`，加 `-e JENKINS_OPTS="--httpPort=10517"`，其余不变。

重建与清理旧半成品节点容器（之前失败留下的 `minikube` 容器从未 provision 成功，里面没有集群数据，可以放心删）：

```bash
# 1) 重建 jenkins-tdm（compose 方式；会保留 jenkins_tdm_home 里的 jobs/凭证）
docker compose -f <jenkins 的 compose 文件> up -d --force-recreate
# 2) 新建的 /opt/minikube-home 卷若属主是 root，需让容器内 jenkins(uid 1000) 可写
docker exec -u 0 jenkins-tdm sh -c 'mkdir -p /opt/minikube-home && chown -R 1000:1000 /opt/minikube-home'
# 3) 清掉旧的半成品节点容器，并在 Jenkins 容器内启动集群
docker rm -f minikube || true
docker exec -it jenkins-tdm bash
#   进入容器后：
#   export MINIKUBE_HOME=/opt/minikube-home
#   minikube delete -p minikube || true
#   bash k8s/minikube-start.sh        # 在仓库工作目录执行（Jenkins 工作区或你挂载的仓库路径）
#   minikube kubectl -- get nodes     # 预期 Ready
```

`k8s/minikube-start.sh` 开头已内置该预检：在非 host 网络的容器里执行会立刻报错并提示以上修复，而不是再等 22 分钟。改完后在 Jenkins 里重跑 `TDM构建(Kubernetes)` 即可。

## 3. 方式 A：Jenkins 自动部署（推荐）

- 在 Jenkins 新建 Pipeline，**Pipeline script from SCM**，Script Path 填 `Jenkinsfile.k8s`。
- 确认 Jenkins agent 的 PATH 里有 `docker`、`minikube`，且 agent 用户能访问 minikube 的 docker 上下文。
- **若 Jenkins 本身跑在 Docker 容器里（如 jenkins-tdm），该容器必须使用 `network_mode: host`**，否则 minikube 的 SSH/API 回环端口不可达，必现 `GUEST_PROVISION ... connection refused`，见 2.2 节。
- 复用现有 7 个全局凭证（无需新建）：
  `tds-mysql-root-pwd / tds-mysql-user / tds-mysql-user-pwd / tds-rabbitmq-user / tds-rabbitmq-pwd / tds-upstream-base-url / tds-deepseek-api-key`。
- 流水线会：构建镜像 → `minikube image load` → 用凭证生成 `tds-secrets` → 按序 apply（00/01/10/20/30/40/50）→ 等 rollout → 打印访问地址 `http://<节点IP>:30080`。

## 4. 方式 B：手动部署

```bash
bash k8s/minikube-start.sh
KCTL="minikube kubectl --"

# 1) 填好密钥（复制模板为 secrets.local.yaml，该文件已加入 .gitignore，勿提交）
cp k8s/02-secrets.example.yaml k8s/secrets.local.yaml   # 编辑替换 CHANGEME
$KCTL apply -f k8s/00-namespace.yaml
$KCTL apply -f k8s/secrets.local.yaml
$KCTL apply -f k8s/01-configmap.yaml

# 2) 构建并导入自定义镜像（服务器 docker 已有 mvn/npm 产物时）
( cd backend && mvn clean package -DskipTests && docker build -t myapp-backend:dev . )
( cd frontend && npm install && npm run build && docker build -t tds-nginx:dev -f deploy/Dockerfile . )
minikube image load myapp-backend:dev
minikube image load tds-nginx:dev

# 3) 部署工作负载（清单默认 tag 即 :dev）
$KCTL apply -f k8s/10-mysql.yaml -f k8s/20-redis.yaml -f k8s/30-rabbitmq.yaml \
            -f k8s/40-backend.yaml -f k8s/50-nginx.yaml

$KCTL -n traffic-data-system get pods -o wide
```

## 5. 数据库初始化

仓库未版本化初始化 SQL（与 docker-compose 部署的现状一致）。`MYSQL_DATABASE=test_data` 会自动建库，但业务表需自行初始化，二选一：

- 从现有 `tds-mysql` 容器导出后导入 k8s MySQL：
  ```bash
  docker exec tds-mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --databases test_data' > /tmp/test_data.sql
  $KCTL -n traffic-data-system exec -i sts/mysql -- sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD"' < /tmp/test_data.sql
  ```
- 或把现有部署目录里 `mysql/initsql/*.sql` 通过 `$KCTL exec -i` 导入。

## 6. 访问入口与本地端口转发（均避开已占用端口）

- 首选：`bash k8s/minikube-start.sh` 已通过 `--ports=30080:30080` 发布，直接访问 `http://<服务器IP>:30080`；Linux 宿主机也可访问 `http://$(minikube ip):30080`。
- 旧版 minikube / 旧集群无法发布 `--ports` 时，安装常驻转发单元（仅二选一，避免与 `--ports` 抢占 30080）：
  ```bash
  sudo cp k8s/tds-nodeport-forward.service /etc/systemd/system/
  sudo systemctl daemon-reload && sudo systemctl enable --now tds-nodeport-forward
  ```
- 临时调试：`$KCTL -n traffic-data-system port-forward --address 0.0.0.0 svc/nginx 30080:19203`。

如需从宿主机临时访问集群内其它服务，**本地端口请避开已占用端口**，例如：

| 目标 | 转发命令（本地端口已避开占用） | 访问 |
|------|-------------------------------|------|
| 后端 backend:8082 | `$KCTL -n traffic-data-system port-forward --address 127.0.0.1 svc/backend 18082:8082` | `http://127.0.0.1:18082` |
| MySQL mysql:3305 | `$KCTL -n traffic-data-system port-forward --address 127.0.0.1 svc/mysql 23306:3305` | `mysql -h127.0.0.1 -P23306` |
| Redis redis:6380 | `$KCTL -n traffic-data-system port-forward --address 127.0.0.1 svc/redis 26379:6380` | `redis-cli -p 26379` |
| RabbitMQ 管理台 15672 | `$KCTL -n traffic-data-system port-forward --address 127.0.0.1 svc/rabbitmq 25672:15672` | `http://127.0.0.1:25672` |

> 不要用 8082 / 13306 / 16379 / 15672 / 19203 做本地转发端口——它们已被 docker-compose 容器占用。

本机没有原生 `kubectl`，若希望手敲 `kubectl`，可装兼容垫片：`sudo install -m 0755 k8s/kubectl-shim.sh /usr/local/bin/kubectl`。

## 7. 验证与排障

```bash
KCTL="minikube kubectl --"
$KCTL -n traffic-data-system get deploy,sts,svc,pvc,pods -o wide
$KCTL -n traffic-data-system get svc nginx -o jsonpath='{.spec.ports[0].nodePort}{"\n"}'   # 应为 30080
$KCTL -n traffic-data-system describe pod <pod>          # 看事件
$KCTL -n traffic-data-system logs deploy/backend --tail=100
$KCTL -n traffic-data-system exec -it sts/mysql -- mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "show databases;"
docker port minikube | grep 30080                        # 宿主机端口映射
curl -I http://127.0.0.1:30080/                          # 入口连通性（应返回 200）
```

常见问题：

- `nodePort 30080 已被占用` / `port is already allocated`：宿主机 30080 被其它进程占用，`ss -ltnp | grep 30080` 排查；或改端口（同时改 `50-nginx.yaml` 和 `minikube-start.sh`）。
- `apply` 报 `provided port is already allocated`：说明旧 nginx Service 还占用原 NodePort 或与其它 Service 冲突，`get svc -A` 检查。
- `http://<服务器IP>:30080` 不通但 `curl http://$(minikube ip):30080` 通：`--ports` 未生效，用第 6 节 systemd 转发兜底（先确认无进程占用 30080）。
- Pod 镜像拉取失败：先 `minikube image load`；数据库/Redis 镜像（mysql:8.0、redis:7-alpine、rabbitmq:3-management）若节点内没有缓存，需要节点能联网拉取或提前 `docker pull` 后 `minikube image load`。`Jenkinsfile.k8s` 第 4 阶段已会自动把宿主机已有的这三个镜像导入 minikube（`--image-mirror-country=cn` 只影响控制面/addon 镜像，工作负载镜像仍是节点内 containerd 直连 Docker Hub，国内经常拉不动）。
- `rollout status statefulset/mysql --timeout=300s` 超时（`Waiting for 1 pods to be ready... error: timed out`）：
  - 先在 Jenkins 失败日志末尾看 `[排障]` 输出，或手动执行 `minikube kubectl -- -n traffic-data-system get pods -o wide` / `describe pod mysql-0` / `get events --sort-by=.lastTimestamp`；
  - 若 `describe pod` 事件是 `Failed to pull image "mysql:8.0"` / `ImagePullBackOff`：按上一条在宿主机 `docker pull mysql:8.0 redis:7-alpine rabbitmq:3-management` 后 `minikube image load` 对应镜像，再删除卡住的 Pod（`minikube kubectl -- -n traffic-data-system delete pod mysql-0 redis-0 rabbitmq-0`）让其用本地镜像重建；
  - 若 Pod 一直是 `Pending`/`ContainerCreating`、`describe node` 显示 `NotReady`：看 `minikube kubectl -- -n kube-system get pods -o wide` 与 `minikube logs --problems`，多为 CNI/kubelet 未就绪（刚启动需等 10~60 秒；持续 NotReady 则检查节点容器日志）。
- 启动时出现 `! Image was not built for the current minikube version. Expected minikube version: v1.38.1 -> Actual minikube version: v1.39.0`：是本地缓存的 `kicbase:v0.0.50` 与 minikube CLI v1.39.0 的版本提示，集群可正常 provision，可忽略；首次 `minikube start --ports` 偶发 `K8S_INSTALL_FAILED ... kubelet.sha256 ... 404` 是阿里云镜像源瞬时问题，脚本不带 `--ports` 的重试会复用已创建的节点容器（30080 映射仍在）并成功。

## 8. 持久化与 pyscript

- MySQL / Redis / RabbitMQ 数据保存在各自 PVC（位于 minikube 节点容器内），删除集群前请备份。
- 后端镜像未打包 `backend/sc`，靠运行时挂载 `/opt/pyscript/sc` 提供 Python 脚本与 `requirements.txt`。可选播种：
  ```bash
  minikube cp backend/sc minikube:/mnt/tds/pyscript/sc
  $KCTL -n traffic-data-system rollout restart deploy/backend
  ```
- 后端日志写入容器内 `/data/logs/app.log`（emptyDir），`$KCTL logs` 也可看标准输出。

## 9. 重要提醒：别再让 Jenkins 清掉 minikube

- minikube 集群的全部状态（含控制面 `/etc/kubernetes/manifests`、证书、etcd 数据、PVC）都在名为 profile 的 docker 容器内。任何 `docker container prune`、`docker rm`、`minikube delete` 都会让集群/manifest 消失。
- `Jenkinsfile.k8s` 的 `post` 只做按镜像名精确删除，绝不写 `docker container/image/volume prune`，也不 `cleanWs()`。
- 如在同一台机器上跑 docker-compose 版 `Jenkinsfile`，同样禁止全局 prune。

## 10. 回滚 / 卸载

```bash
KCTL="minikube kubectl --"
$KCTL -n traffic-data-system rollout undo deployment/backend
$KCTL -n traffic-data-system rollout undo deployment/nginx
$KCTL delete -f k8s/50-nginx.yaml -f k8s/40-backend.yaml -f k8s/30-rabbitmq.yaml \
              -f k8s/20-redis.yaml -f k8s/10-mysql.yaml --wait=false
# 彻底删除命名空间（含 PVC 数据）：
$KCTL delete namespace traffic-data-system
```
