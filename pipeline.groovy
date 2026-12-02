
pipeline {
    agent any

    environment {
        APP_USER       = 'ubuntu'
        APP_SERVER     = '172.31.9.86'

        GIT_REPO       = 'https://github.com/Priya-Sanodiya/Project-1.git'
        GIT_BRANCH     = 'main'

        IMAGE_NAME     = 'project-1'
        CONTAINER_NAME = 'project-1-container'

        AWS_REGION     = 'ap-south-1'
        ECR_REGISTRY   = '370910343687.dkr.ecr.ap-south-1.amazonaws.com'
        ECR_REPOSITORY = 'shopease-frontend'
        ECR_IMAGE      = '370910343687.dkr.ecr.ap-south-1.amazonaws.com/shopease-frontend'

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

        stage('Validate Docker Files') {
            steps {
                sh '''
                    set -e
                    test -f dockerfile
                    test -f nginx.conf
                    test -f package.json
                    echo "Docker files validation successful"
                '''
            }
        }

        stage('Build Docker Image') {
            steps {
                sh '''
                    set -e

                    docker build --pull --no-cache \
                        -t ${IMAGE_NAME}:${BUILD_NUMBER} \
                        -t ${IMAGE_NAME}:latest \
                        -f dockerfile .

                    echo "Docker image built successfully"
                    docker images ${IMAGE_NAME}
                '''
            }
        }

        stage('Trivy Security Scan') {
            steps {
                sh '''
                    set -e

                    trivy image \
                        --severity HIGH,CRITICAL \
                        --exit-code 0 \
                        ${IMAGE_NAME}:${BUILD_NUMBER}

                    trivy image \
                        --severity HIGH,CRITICAL \
                        --exit-code 0 \
                        --format json \
                        --output trivy-report-${BUILD_NUMBER}.json \
                        ${IMAGE_NAME}:${BUILD_NUMBER}

                    echo "Trivy report generated"
                '''
            }
        }

        stage('Archive Trivy Report') {
            steps {
                archiveArtifacts(
                    artifacts: "trivy-report-${BUILD_NUMBER}.json",
                    fingerprint: true
                )
                echo 'Trivy report archived successfully'
            }
        }

        stage('Trivy Security Quality Gate') {
            steps {
                sh '''
                    set -e

                    trivy image \
                        --severity HIGH,CRITICAL \
                        --exit-code 1 \
                        ${IMAGE_NAME}:${BUILD_NUMBER}

                    echo "Trivy Security Quality Gate PASSED!"
                '''
            }
        }

        stage('Login to AWS ECR') {
            steps {
                sh '''
                    set -e

                    aws sts get-caller-identity

                    aws ecr get-login-password \
                        --region ${AWS_REGION} | \
                    docker login \
                        --username AWS \
                        --password-stdin ${ECR_REGISTRY}

                    echo "ECR login successful"
                '''
            }
        }

        stage('Push Docker Image to ECR') {
            steps {
                sh '''
                    set -e

                    docker tag \
                        ${IMAGE_NAME}:${BUILD_NUMBER} \
                        ${ECR_IMAGE}:${BUILD_NUMBER}

                    docker tag \
                        ${IMAGE_NAME}:${BUILD_NUMBER} \
                        ${ECR_IMAGE}:latest

                    docker push ${ECR_IMAGE}:${BUILD_NUMBER}
                    docker push ${ECR_IMAGE}:latest

                    echo "Docker images pushed successfully to ECR"
                '''
            }
        }

        stage('Deploy Container') {
            steps {
                sshagent(credentials: ['app-server-ssh']) {
                    sh '''
                        ssh -o StrictHostKeyChecking=no \
                            ${APP_USER}@${APP_SERVER} "
                                set -e

                                aws sts get-caller-identity

                                aws ecr get-login-password \
                                    --region ${AWS_REGION} | \
                                docker login \
                                    --username AWS \
                                    --password-stdin ${ECR_REGISTRY}

                                docker pull ${ECR_IMAGE}:${BUILD_NUMBER}

                                docker rm -f ${CONTAINER_NAME} || true

                                docker run -d \
                                    --name ${CONTAINER_NAME} \
                                    --restart unless-stopped \
                                    -p 80:80 \
                                    ${ECR_IMAGE}:${BUILD_NUMBER}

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
                        ssh -o StrictHostKeyChecking=no \
                            ${APP_USER}@${APP_SERVER} "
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
            echo 'SUCCESS: SonarQube, Trivy, ECR push and deployment completed!'
        }

        failure {
            echo 'FAILED: Pipeline unsuccessful. Check Jenkins Console Output.'
        }

        always {
            echo 'CI/CD Pipeline execution completed.'
        }
    }
}
