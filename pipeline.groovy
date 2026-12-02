
pipeline {
    agent any

    environment {
        APP_USER       = 'ubuntu'
        APP_SERVER     = '172.31.9.86'
        REPO_DIR       = '/home/ubuntu/Project-1'

        GIT_REPO       = 'https://github.com/Priya-Sanodiya/Project-1.git'
        GIT_BRANCH     = 'main'

        IMAGE_NAME     = 'project-1'
        CONTAINER_NAME = 'project-1-container'

        SONAR_PROJECT_KEY = 'ShopEase'
    }

    stages {

        stage('Checkout SCM') {
            steps {
                echo 'Checking out source code from GitHub'
                checkout scm
            }
        }

        stage('SonarQube Code Analysis') {
            steps {
                script {
                    def scannerHome = tool 'SonarScanner'

                    withSonarQubeEnv('SonarQube') {
                        sh """
                            ${scannerHome}/bin/sonar-scanner \
                            -Dsonar.projectKey=${SONAR_PROJECT_KEY} \
                            -Dsonar.projectName=ShopEase \
                            -Dsonar.sources=. \
                            -Dsonar.exclusions=**/node_modules/**,**/.next/**,**/out/**,**/coverage/** \
                            -Dsonar.sourceEncoding=UTF-8
                        """
                    }
                }
            }
        }

        stage('SonarQube Quality Gate') {
            steps {
                timeout(time: 5, unit: 'MINUTES') {
                    waitForQualityGate abortPipeline: true
                }
            }
        }

        stage('GitHub - Pull Latest Code') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh -o StrictHostKeyChecking=no ${APP_USER}@${APP_SERVER} "
                            set -e
                            if [ -d ${REPO_DIR}/.git ]; then
                                cd ${REPO_DIR}
                                git fetch origin
                                git reset --hard origin/${GIT_BRANCH}
                            else
                                git clone -b ${GIT_BRANCH} ${GIT_REPO} ${REPO_DIR}
                            fi
                            echo 'Latest GitHub code downloaded'
                        "
                    '''
                }
            }
        }

        stage('Validate Docker Files') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh -o StrictHostKeyChecking=no ${APP_USER}@${APP_SERVER} "
                            set -e
                            cd ${REPO_DIR}

                            test -f dockerfile
                            test -f nginx.conf
                            test -f package.json

                            echo 'Docker files validation successful'
                        "
                    '''
                }
            }
        }

        stage('Build Docker Image') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh -o StrictHostKeyChecking=no ${APP_USER}@${APP_SERVER} "
                            set -e
                            cd ${REPO_DIR}

                            docker build \
                                -t ${IMAGE_NAME}:${BUILD_NUMBER} \
                                -t ${IMAGE_NAME}:latest \
                                -f dockerfile .

                            echo 'Docker image built successfully'
                            docker images ${IMAGE_NAME}
                        "
                    '''
                }
            }
        }

        stage('Trivy Security Scan') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh -o StrictHostKeyChecking=no ${APP_USER}@${APP_SERVER} "
                            set -e

                            echo 'Starting Trivy Security Scan'

                            trivy image \
                                --severity HIGH,CRITICAL \
                                --exit-code 0 \
                                ${IMAGE_NAME}:${BUILD_NUMBER}

                            trivy image \
                                --severity HIGH,CRITICAL \
                                --exit-code 0 \
                                --format json \
                                --output ${REPO_DIR}/trivy-report-${BUILD_NUMBER}.json \
                                ${IMAGE_NAME}:${BUILD_NUMBER}

                            echo 'Trivy Security Scan completed'
                            echo 'Security report generated'
                        "
                    '''
                }
            }
        }

        stage('Archive Trivy Report') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        scp -o StrictHostKeyChecking=no \
                            ${APP_USER}@${APP_SERVER}:${REPO_DIR}/trivy-report-${BUILD_NUMBER}.json \
                            trivy-report-${BUILD_NUMBER}.json
                    '''
                }

                archiveArtifacts(
                    artifacts: "trivy-report-${BUILD_NUMBER}.json",
                    fingerprint: true
                )

                echo 'Trivy report archived successfully'
            }
        }
        
stage('Trivy Security Quality Gate') {
    steps {
        sshagent(credentials: ['app-server-ssh']) {
            sh '''
                ssh -o StrictHostKeyChecking=no ${APP_USER}@${APP_SERVER} "
                    set -e

                    echo 'Checking HIGH and CRITICAL vulnerabilities...'

                    trivy image \
                        --severity HIGH,CRITICAL \
                        --exit-code 1 \
                        ${IMAGE_NAME}:${BUILD_NUMBER}

                    echo 'Security Quality Gate PASSED!'
                "
            '''
        }
    }
}

        stage('Deploy Container') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh -o StrictHostKeyChecking=no ${APP_USER}@${APP_SERVER} "
                            set -e

                            docker rm -f ${CONTAINER_NAME} || true

                            docker run -d \
                                --name ${CONTAINER_NAME} \
                                --restart unless-stopped \
                                -p 80:80 \
                                ${IMAGE_NAME}:${BUILD_NUMBER}

                            echo 'Container deployed successfully'
                            docker ps
                        "
                    '''
                }
            }
        }

        stage('Verify Deployment') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh -o StrictHostKeyChecking=no ${APP_USER}@${APP_SERVER} "
                            set -e

                            docker inspect -f '{{.State.Running}}' \
                                ${CONTAINER_NAME} | grep -qx true

                            curl -fsS http://localhost/ -o /dev/null

                            echo 'Website health check successful'
                        "
                    '''
                }
            }
        }
    }

    post {
        success {
            echo 'SUCCESS: SonarQube, Trivy scan, report archiving and deployment completed!'
        }

        failure {
            echo 'FAILED: Pipeline unsuccessful.'
            echo 'Check the Jenkins Console Output.'
        }

        always {
            echo 'CI/CD Pipeline execution completed.'
        }
    }
}

