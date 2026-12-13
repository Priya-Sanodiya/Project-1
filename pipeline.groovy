
pipeline {
    agent any

    environment {
        GIT_REPO          = 'https://github.com/Priya-Sanodiya/Project-1.git'
        GIT_BRANCH        = 'main'

        IMAGE_NAME        = 'project-1'

        AWS_REGION        = 'ap-south-1'
        ECR_REGISTRY      = '370910343687.dkr.ecr.ap-south-1.amazonaws.com'
        ECR_REPOSITORY    = 'shopease-frontend'
        ECR_IMAGE         = '370910343687.dkr.ecr.ap-south-1.amazonaws.com/shopease-frontend'

        SONAR_PROJECT_KEY = 'ShopEase'

        ANSIBLE_DIR       = '/var/lib/jenkins/ansible-shopease'
        ANSIBLE_INVENTORY = '/var/lib/jenkins/ansible-shopease/inventory/hosts'
        DEV_PLAYBOOK      = '/var/lib/jenkins/ansible-shopease/playbooks/deploy-dev.yml'
        STAGING_PLAYBOOK  = '/var/lib/jenkins/ansible-shopease/playbooks/deploy-staging.yml'
        PROD_PLAYBOOK     = '/var/lib/jenkins/ansible-shopease/playbooks/deploy-prod.yml'
    }

    stages {

        stage('Checkout SCM') {
            steps {
                echo 'Checking out ShopEase source code'
                checkout scm
            }
        }

        stage('Check Ansible Setup') {
            steps {
                sh '''
                    set -e

                    ansible-playbook --version

                    test -r ${ANSIBLE_INVENTORY}
                    test -r ${DEV_PLAYBOOK}
                    test -r ${STAGING_PLAYBOOK}
                    test -r ${PROD_PLAYBOOK}

                    echo "Checking Ansible playbook syntax..."

                    ansible-playbook -i ${ANSIBLE_INVENTORY} ${DEV_PLAYBOOK} --syntax-check
                    ansible-playbook -i ${ANSIBLE_INVENTORY} ${STAGING_PLAYBOOK} --syntax-check
                    ansible-playbook -i ${ANSIBLE_INVENTORY} ${PROD_PLAYBOOK} --syntax-check

                    echo "Ansible configuration and syntax verified"
                '''
            }
        }

        // UNIT TESTING MUST RUN BEFORE SONARQUBE ANALYSIS
        stage('Unit Testing') {
            steps {
                sh '''
                    set -e

                    echo "Checking Node.js and npm..."
                    node --version
                    npm --version

                    echo "Installing project dependencies..."
                    npm ci

                    echo "Running ShopEase unit tests with coverage..."
                    npm test -- --coverage --ci

                    echo "Checking Jest coverage report..."
                    test -f coverage/lcov.info

                    echo "Coverage report generated successfully"
                '''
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
                            -Dsonar.javascript.lcov.reportPaths=coverage/lcov.info \
                            -Dsonar.exclusions=**/node_modules/**,**/.next/**,**/out/**,**/coverage/**,**/__tests__/** \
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

                    echo "Trivy Security Quality Gate PASSED"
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

                    echo "Image pushed to ECR"
                    echo "Build tag: ${BUILD_NUMBER}"
                '''
            }
        }

        stage('Deploy to Development using Ansible') {
            steps {
                sh '''
                    set -e

                    ansible-playbook \
                        -i ${ANSIBLE_INVENTORY} \
                        ${DEV_PLAYBOOK} \
                        -e "ecr_tag=${BUILD_NUMBER}"

                    echo "Development deployment successful"
                '''
            }
        }

        stage('Deploy to Staging using Ansible') {
            steps {
                sh '''
                    set -e

                    ansible-playbook \
                        -i ${ANSIBLE_INVENTORY} \
                        ${STAGING_PLAYBOOK} \
                        -e "ecr_tag=${BUILD_NUMBER}"

                    echo "Staging deployment successful"
                '''
            }
        }

        stage('Approve Production Deployment') {
            steps {
                script {
                    timeout(time: 30, unit: 'MINUTES') {
                        input(
                            message: "Development and Staging deployment passed. Approve ShopEase build ${BUILD_NUMBER} for Production?",
                            ok: 'Deploy to Production'
                        )
                    }
                }
            }
        }

        stage('Deploy to Production using Ansible') {
            steps {
                sh '''
                    set -e

                    ansible-playbook \
                        -i ${ANSIBLE_INVENTORY} \
                        ${PROD_PLAYBOOK} \
                        -e "ecr_tag=${BUILD_NUMBER}"

                    echo "Production deployment successful"
                '''
            }
        }
    }

   
post {
    success {
        echo 'SUCCESS: ShopEase CI/CD completed!'

        emailext(
            to: 'priyasanodiya6868@gmail.com',
            subject: "SUCCESS: ${env.JOB_NAME} #${env.BUILD_NUMBER}",
            mimeType: 'text/html',
            body: """
                <h2>ShopEase Deployment Successful!</h2>
                <p><b>Build:</b> ${env.BUILD_NUMBER}</p>
                <p><b>Status:</b> SUCCESS</p>
                <p>Development, Staging and Production deployment completed.</p>
                <p><a href="${env.BUILD_URL}">View Jenkins Build</a></p>
            """
        )
    }

    failure {
        echo 'FAILED: Check Jenkins Console Output.'

        emailext(
            to: 'priyasanodiya6868@gmail.com',
            subject: "FAILED: ${env.JOB_NAME} #${env.BUILD_NUMBER}",
            mimeType: 'text/html',
            body: """
                <h2>ShopEase Pipeline Failed</h2>
                <p><b>Build:</b> ${env.BUILD_NUMBER}</p>
                <p><b>Status:</b> FAILURE</p>
                <p>Please check the Jenkins Console Output.</p>
                <p><a href="${env.BUILD_URL}">View Jenkins Build</a></p>
            """
        )
    }

    aborted {
        emailext(
            to: 'priyasanodiya6868@gmail.com',
            subject: "ABORTED: ${env.JOB_NAME} #${env.BUILD_NUMBER}",
            body: "ShopEase pipeline was aborted. Build: ${env.BUILD_URL}"
        )
    }

    always {
        echo 'CI/CD Pipeline execution completed.'
    }
}
}

