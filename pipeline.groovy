
pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
    }

    environment {
        APP_SERVER = '172.31.9.86'
        APP_USER = 'ubuntu'
        REPO_URL = 'https://github.com/Priya-Sanodiya/Project-1.git'
        REPO_DIR = '/home/ubuntu/Project-1'

        IMAGE_NAME = 'project-1'
        CONTAINER_NAME = 'project-1-container'
        DOCKERFILE = 'dockerfile'

        SONAR_PROJECT_KEY = 'ShopEase'
    }


stage('Checkout Source for SonarQube') {
            steps {
                git branch: 'main',
                    url: "${REPO_URL}"

                echo 'Source code checked out on Jenkins'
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
                    script {
                        def qg = waitForQualityGate()

                        echo "Quality Gate Status: ${qg.status}"

                        if (qg.status != 'OK') {
                            error "Quality Gate failed: ${qg.status}"
                        }
                    }
                }
            }
        }

        stage('GitHub - Pull Latest Code') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh ${APP_USER}@${APP_SERVER} "
                            set -e

                            if [ -d ${REPO_DIR}/.git ]; then
                                cd ${REPO_DIR}
                                git fetch origin main
                                git reset --hard origin/main
                            else
                                git clone ${REPO_URL} ${REPO_DIR}
                            fi

                            echo 'Latest GitHub code downloaded'
                            git log -1 --oneline
                        "
                    '''
                }
            }
        }

        stage('Validate Docker Files') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh ${APP_USER}@${APP_SERVER} "
                            set -e
                            cd ${REPO_DIR}

                            test -f ${DOCKERFILE}
                            test -f nginx.conf
                            test -f next.config.ts

                            echo 'Docker and Nginx configuration found'
                        "
                    '''
                }
            }
        }

        stage('Build Docker Image') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh ${APP_USER}@${APP_SERVER} "
                            set -e
                            cd ${REPO_DIR}

                            docker build \
                                --pull \
                                -t ${IMAGE_NAME}:${BUILD_NUMBER} \
                                -t ${IMAGE_NAME}:latest \
                                -f ${DOCKERFILE} .

                            echo 'Docker image built successfully'
                        "
                    '''
                }
            }
        }

        // NEW STAGE: TRIVY SECURITY SCAN
        stage('Trivy Security Scan') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh ${APP_USER}@${APP_SERVER} "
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
                scp ${APP_USER}@${APP_SERVER}:${REPO_DIR}/trivy-report-${BUILD_NUMBER}.json \
                    trivy-report-${BUILD_NUMBER}.json
            '''
        }

        archiveArtifacts(
            artifacts: "trivy-report-${BUILD_NUMBER}.json",
            fingerprint: true
        )

        echo 'Trivy security report archived successfully'
    }
}


        stage('Deploy Container') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh ${APP_USER}@${APP_SERVER} "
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
                        ssh ${APP_USER}@${APP_SERVER} "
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
            echo 'SUCCESS: SonarQube, Trivy scan and deployment completed!'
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
