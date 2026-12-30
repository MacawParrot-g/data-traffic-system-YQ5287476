pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()   // 同一 Job 不允许并发
        lock('tds-docker-daemon')   // 跨 Job 互斥：与 Jenkinsfile.k8s 共用同一把锁，二者绝不并发
    }

    environment {
        // === 后端配置（用 Commit SHA 做标签，避免覆盖产生悬空） ===
        GIT_COMMIT_SHORT = sh(script: 'git rev-parse --short HEAD', returnStdout: true).trim()
        BACKEND_IMAGE = "myapp-backend:${env.GIT_COMMIT?.take(7) ?: 'unknown'}"
        JAR_NAME = 'Automatic_test_script-1.0-SNAPSHOT.jar'

        // === 部署配置 ===
        DEPLOY_DIR = '/opt/traffic-data-system-YQ5287476'
        COMPOSE_FILE = 'docker-compose.cicd.yml'

        // === 缓存目录 ===
        MAVEN_CACHE = '/opt/jenkins-cache/.m2/repository'
        NPM_CACHE = '/opt/jenkins-cache/node_modules'

        // === 启用 BuildKit ===
        DOCKER_BUILDKIT = '1'
    }

    parameters {
        choice(name: 'DEPLOY_SCOPE', choices: ['all', 'backend', 'frontend'], description: '选择部署范围')
    }

    stages {
        stage('1. 拉取代码') {
            steps {
                script {
                    env.GIT_COMMIT_SHORT = sh(
                        script: 'git rev-parse --short HEAD',
                        returnStdout: true
                    ).trim()

                    env.BACKEND_IMAGE = "myapp-backend:${env.GIT_COMMIT_SHORT}"
                }

                echo '>>> 重置工作区...'
                sh 'git reset --hard HEAD'
                sh 'git clean -fd'
                checkout scm
                echo '>>> 当前提交：'
                sh 'git log -1 --format=fuller'
            }
        }

        stage('2. 并行构建前后端') {
            parallel {
                stage('后端构建') {
                    steps {
                        dir('backend') {
                            echo '>>> 构建后端 JAR 包...'
                            sh """
                                mkdir -p ${MAVEN_CACHE}
                                mvn clean package -DskipTests \\
                                    -Dmaven.repo.local=${MAVEN_CACHE}
                            """

                            echo '>>> 构建 Docker 镜像（标签: ${GIT_COMMIT_SHORT}）...'
                            sh """
                                docker build --force-rm \\
                                    -t ${BACKEND_IMAGE} \\
                                    -t myapp-backend:latest .
                            """
                        }
                    }
                }

                stage('前端构建') {
                    steps {
                        dir('frontend') {
                            echo '>>> 安装前端依赖...'
                            sh """
                                if [ -d "${NPM_CACHE}" ] && [ -s "${NPM_CACHE}/.package-lock.json" ]; then
                                    echo "缓存命中"
                                    cp -r ${NPM_CACHE}/* ./node_modules/ 2>/dev/null || true
                                fi
                                npm install
                                mkdir -p ${NPM_CACHE}
                                cp -rf node_modules/* ${NPM_CACHE}/
                            """

                            echo '>>> 构建前端...'
                              sh 'npm run build'
                              sh '''
                                 rm -rf ../nginx/html/dist
                                 mkdir -p ../nginx/html/dist
                                 cp -rf dist/* ../nginx/html/dist/
                                 '''
                        }
                    }
                }
            }
        }

        stage('3. 部署') {
            steps {
                echo '>>> 准备部署目录...'
                    sh """
                        mkdir -p ${DEPLOY_DIR}/persistent-data/{mysql,redis,rabbitmq,export,nginx-logs,rocketmq}
                        mkdir -p ${DEPLOY_DIR}/mysql/initsql
                        cp -f docker-compose.cicd.yml ${DEPLOY_DIR}/
                        mkdir -p ${DEPLOY_DIR}/frontend/deploy
                        cp -rf frontend/deploy ${DEPLOY_DIR}/frontend/
                        rm -rf ${DEPLOY_DIR}/frontend/dist
                        cp -rf frontend/dist ${DEPLOY_DIR}/frontend/
                        cp -rf mysql ${DEPLOY_DIR}/ 2>/dev/null || true
                        cp -rf redis ${DEPLOY_DIR}/ 2>/dev/null || true
                        # RocketMQ 迁移：config/ 里是 broker.conf 等运行时配置，必须显式铺到部署目录；
                        # 否则 compose 里 ./config/rocketmq/broker.conf 源不存在 → Docker 会静默创建同名空目录占位 → broker 用 Properties.load 读它会 "Is a directory" 崩溃。
                        mkdir -p ${DEPLOY_DIR}/config/rocketmq
                        cp -rf config/rocketmq/. ${DEPLOY_DIR}/config/rocketmq/ 2>/dev/null || true
                          """

                echo '>>> 生成 .env...'
                                                withCredentials([
                                                    string(credentialsId: 'tds-mysql-root-pwd',  variable: 'MYSQL_ROOT_PWD'),
                                                    string(credentialsId: 'tds-mysql-user',      variable: 'MYSQL_USER_VAL'),
                                                    string(credentialsId: 'tds-mysql-user-pwd',  variable: 'MYSQL_USER_PWD'),
                                                    string(credentialsId: 'tds-rabbitmq-user',   variable: 'RABBITMQ_USER_VAL'),
                                                    string(credentialsId: 'tds-rabbitmq-pwd',    variable: 'RABBITMQ_PWD'),
                                                    string(credentialsId: 'tds-upstream-base-url', variable: 'UPSTREAM_URL'),
                                                    string(credentialsId: 'tds-deepseek-api-key', variable: 'DEEPSEEK_API_KEY_VAL')
                                                ]) {
                                                    sh """
                                cat > ${DEPLOY_DIR}/.env << ENVEOF
                                MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PWD}
                                MYSQL_USER=${MYSQL_USER_VAL}
                                MYSQL_PASSWORD=${MYSQL_USER_PWD}
                                RABBITMQ_USER=${RABBITMQ_USER_VAL}
                                RABBITMQ_PASSWORD=${RABBITMQ_PWD}
                                UPSTREAM_BASE_URL=${UPSTREAM_URL}
                                DEEPSEEK_API_KEY=${DEEPSEEK_API_KEY_VAL}
                                ENVEOF
                                """
                                                    sh "chmod 600 ${DEPLOY_DIR}/.env"
                                                }

                echo ">>> 部署范围: [${params.DEPLOY_SCOPE}]..."
                // 注意：这里不要用 dir("${DEPLOY_DIR}")，否则 durable-task 会在 ${DEPLOY_DIR}
                // 同级（即 /opt）创建 ${DEPLOY_DIR}@tmp 控制目录，而 /opt 属 root，jenkins(uid1000)
                // 无写权限 → AccessDeniedException。改为在 sh 内部 cd，控制目录留在 workspace 下。
                sh """
                    set -e
                    cd ${DEPLOY_DIR}
                    rm -rf persistent-data/nginx-logs/*

                    # 先销毁旧容器，确保环境变量和镜像更新生效
                    docker compose -f ${COMPOSE_FILE} down

                    if [ "${params.DEPLOY_SCOPE}" = "frontend" ] || [ "${params.DEPLOY_SCOPE}" = "all" ]; then
                        docker compose -f ${COMPOSE_FILE} up -d --build
                    fi

                    # 如果以后需要单独部署后端，可以取消下面的注释
                    # if [ "${params.DEPLOY_SCOPE}" = "backend" ]; then
                    #     docker compose -f ${COMPOSE_FILE} up -d --build --no-deps backend
                    # fi
                """

                echo '>>> 部署完成！'
            }
        }
    } // stages 块在这里结束

    // post 块必须放在 stages 的外面，和 stages 同级
    post {
        always {
            echo '>>> 安全清理 Docker 资源（仅限本项目，绝不全局 prune，避免误删 minikube）'
            sh '''
                # 1) 只删除本项目的停止容器（容器名前缀 tds-），绝不用 `docker container prune`
                #    —— 全局 prune 会把处于 stopped 状态的 minikube 容器一起删掉，导致集群/manifest 丢失
                docker ps -aq --filter "name=tds-" --filter "status=exited" | xargs -r docker rm || true

                # 2) 只清理旧的 myapp-backend / tds-nginx 镜像：按创建时间保留最近 3 个，
                #    按镜像 ID 去重，且不加 -f（正在被容器使用的镜像不会被删）；绝不碰其它仓库，不用 image prune
                for repo in myapp-backend tds-nginx; do
                    docker images "$repo" --format '{{.ID}}\t{{.CreatedAt}}' \
                      | sort -k2 -r \
                      | awk '!seen[$1]++' \
                      | tail -n +4 \
                      | awk '{print $1}' \
                      | xargs -r docker rmi || true
                done

                # 3) 构建缓存：带时间过滤，仅清旧缓存，不影响镜像与 minikube
                docker builder prune -f --filter "until=48h" || true
            '''
            cleanWs()
        }
        failure {
            echo '❌ 流水线执行失败！'
        }
        success {
            echo "✅ 部署成功！镜像标签: ${env.GIT_COMMIT_SHORT}"
        }
    }
}
