# 🛒 Next.js E-Commerce Application – AWS CI/CD Deployment

A responsive e-commerce frontend application built using Next.js, React.js and Tailwind CSS, deployed on AWS EC2 using an automated CI/CD pipeline with Jenkins, Docker and Nginx.

This project also integrates SonarQube for code-quality analysis and Trivy for Docker image vulnerability scanning.

## 🚀 Project Overview

This project demonstrates an end-to-end DevOps deployment workflow.

The application source code is maintained in GitHub. Jenkins automates the CI/CD pipeline, Docker builds and runs the application container, and Nginx serves the frontend.

SonarQube performs static code-quality analysis, while Trivy scans Docker images for security vulnerabilities.

The pipeline includes quality and security gates to prevent deployment when the configured requirements are not satisfied.

## 🛠️ Technologies Used

| Technology | Purpose |
|---|---|
| Next.js | Frontend application |
| React.js | UI development |
| Tailwind CSS | Responsive styling |
| Git & GitHub | Source code management |
| AWS EC2 | Cloud infrastructure |
| Ubuntu | Operating system |
| Jenkins | CI/CD automation |
| Groovy | Jenkins Pipeline scripting |
| Docker | Application containerization |
| Nginx | Web server |
| SonarQube | Code-quality analysis |
| Trivy | Docker image vulnerability scanning |
| SSH | Secure server connectivity |

## 🏗️ Project Architecture

```text
                  Developer
                      |
                      v
                GitHub Repository
                      |
                      v
                  Jenkins EC2
                 Ubuntu Server
                      |
                      v
                Jenkins Pipeline
                      |
             +--------+---------+
             |                  |
             v                  v
       SonarQube Analysis   GitHub Checkout
             |                  |
             v                  v
       Quality Gate       Pull Latest Code
                                |
                                v
                         SSH Connection
                                |
                                v
                        Application EC2
                          Ubuntu Server
                                |
                                v
                          Docker Build
                                |
                                v
                          Docker Image
                                |
                                v
                          Trivy Scan
                                |
                                v
                       Trivy Security Gate
                                |
                                v
                       Docker Container
                                |
                                v
                              Nginx
                                |
                                v
                      E-Commerce Website
                             Port 80
```

**SonarQube Server:** A separate EC2 instance hosts SonarQube Community Edition on port 9000.

## 📂 Project Structure

```text
Project-1/
│
├── app/
│   ├── page.tsx
│   ├── layout.tsx
│   └── globals.css
│
├── public/
│   └── static assets
│
├── dockerfile
├── nginx.conf
├── next.config.ts
├── package.json
├── package-lock.json
├── pipeline.groovy
└── README.md
```

## 💻 Frontend Features

- Responsive e-commerce homepage
- Modern navigation bar
- Product search
- Product categories
- Featured products
- Product pricing and discounts
- Add-to-cart functionality
- Newsletter subscription demo
- Responsive mobile layout

**Note:** This is a frontend demonstration. Backend services, authentication, payment integration and persistent cart storage are not included.

## ☁️ AWS Infrastructure

Three separate EC2 instances are used for the project.

### 1. Jenkins Server

- Operating System: Ubuntu
- Jenkins installed and configured
- Git integration
- Docker build automation
- Jenkins Pipeline configured
- SSH connectivity with Application EC2
- SonarQube and Trivy pipeline integration

### 2. Application Server

- Operating System: Ubuntu
- Docker installed
- Git installed
- Nginx configured
- Next.js application deployed through Docker
- Trivy image scanning
- Docker container deployment and verification

### 3. SonarQube Server

- Operating System: Ubuntu
- Docker installed
- SonarQube Community Edition deployed
- Project created with key `ShopEase`
- Dashboard exposed on port 9000
- Jenkins webhook integration configured

## 🔐 Jenkins and Application Server Connection

SSH authentication is configured between the Jenkins EC2 instance and Application EC2 instance.

Jenkins SSH credential:

```text
Credential ID: app-server-ssh
Username: ubuntu
Authentication: SSH Private Key
```

The Jenkins SSH credential is used by the pipeline to connect securely to the Application EC2 server.

## 🐳 Docker Configuration

The application is packaged using a custom multi-stage Dockerfile.

The Next.js application uses static export:

```typescript
const nextConfig = {
  output: "export",
};

export default nextConfig;
```

The Docker build uses Node.js to build the application and copies the generated static files into the Nginx web directory.

### Dockerfile

```dockerfile
FROM node:22-alpine AS builder

WORKDIR /app

COPY package*.json ./

RUN npm ci

COPY . .

RUN npm run build

FROM nginx:alpine

RUN apk update && apk upgrade --no-cache

RUN rm -rf /usr/share/nginx/html/*

COPY --from=builder /app/out /usr/share/nginx/html

COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
```

### Build Docker Image

```bash
docker build --pull --no-cache \
  -t project-1:latest \
  -f dockerfile .
```

### Run Docker Container

```bash
docker run -d \
  --name project-1-container \
  --restart unless-stopped \
  -p 80:80 \
  project-1:latest
```

## ⚙️ CI/CD Pipeline

Jenkins Declarative Pipeline automates the application deployment workflow.

Pipeline script: `pipeline.groovy`

### Pipeline Stages

1. **Checkout SCM**
   - Connects to the GitHub repository.
   - Retrieves the latest pipeline and application source code.

2. **SonarQube Code Analysis**
   - Performs static code-quality analysis.
   - Sends analysis results to SonarQube.

3. **SonarQube Quality Gate**
   - Checks the configured code-quality requirements.
   - Blocks the pipeline if the Quality Gate fails.

4. **GitHub – Pull Latest Code**
   - Connects to the Application EC2 server.
   - Retrieves the latest application code.

5. **Validate Docker Files**
   - Validates Docker-related configuration files.

6. **Build Docker Image**
   - Builds the Next.js application image.
   - Uses build-specific and latest image tags.
   - Pulls updated base images and rebuilds without cached layers.

7. **Trivy Security Scan**
   - Scans the Docker image for HIGH and CRITICAL vulnerabilities.
   - Generates a security scan report.

8. **Archive Trivy Report**
   - Generates and archives the JSON vulnerability report as a Jenkins build artifact.

9. **Trivy Security Quality Gate**
   - Checks the configured HIGH and CRITICAL vulnerability threshold.
   - Fails the pipeline when vulnerabilities are detected.

10. **Deploy Container**
    - Deploys the Docker container on Application EC2.
    - Runs the frontend through Nginx.

11. **Verify Deployment**
    - Verifies the application deployment.

12. **Post Actions**
    - Executes configured pipeline post-build actions.

## 🔍 SonarQube Integration

SonarQube is integrated with Jenkins for static code-quality analysis.

### Configuration

```text
SonarQube Edition: Community Edition
Project Name: ShopEase
Project Key: ShopEase
Port: 9000
```

### SonarQube Analysis Properties

```bash
-Dsonar.projectKey=ShopEase
-Dsonar.projectName=ShopEase
-Dsonar.sources=.
-Dsonar.exclusions=**/node_modules/**,**/.next/**,**/out/**,**/coverage/**
-Dsonar.sourceEncoding=UTF-8
```

### Quality Gate

Jenkins waits for the SonarQube Quality Gate result using:

```groovy
waitForQualityGate()
```

**Result:** SonarQube Code Analysis and Quality Gate successfully passed in the latest successful Jenkins build.

## 🛡️ Trivy Security Scanning

Trivy is integrated into Jenkins to identify known vulnerabilities in Docker images.

### Security Scan Command

```bash
trivy image \
  --severity HIGH,CRITICAL \
  --exit-code 0 \
  project-1:latest
```

### Generate JSON Security Report

```bash
trivy image \
  --severity HIGH,CRITICAL \
  --exit-code 0 \
  --format json \
  --output trivy-report.json \
  project-1:latest
```

### Trivy Security Quality Gate

```bash
trivy image \
  --severity HIGH,CRITICAL \
  --exit-code 1 \
  project-1:latest
```

The security gate prevents deployment when HIGH or CRITICAL vulnerabilities are detected.

### Latest Security Scan Results

| Security Metric | Result |
|---|---:|
| Alpine Version | 3.24.4 |
| HIGH Vulnerabilities | 0 |
| CRITICAL Vulnerabilities | 0 |
| Trivy Scan | Passed |
| Trivy Quality Gate | Passed |

**Result:** The latest manual Trivy scan of `project-1:latest` reported zero HIGH and zero CRITICAL vulnerabilities.

## 🔄 Deployment Workflow

Whenever application code is updated and pushed to GitHub, the Jenkins pipeline retrieves the source code and performs the configured quality, security and deployment stages.

```text
Developer Pushes Code
         |
         v
GitHub Main Branch
         |
         v
Jenkins Pipeline
         |
         v
SonarQube Code Analysis
         |
         v
SonarQube Quality Gate
         |
         v
Pull Latest Application Code
         |
         v
Validate Docker Files
         |
         v
Build Docker Image
         |
         v
Trivy Security Scan
         |
         v
Archive Security Report
         |
         v
Trivy Security Quality Gate
         |
         v
Deploy Docker Container
         |
         v
Verify Deployment
         |
         v
Nginx Serves Website
```

Only a build that passes the configured quality and security gates proceeds to deployment.

## 🔌 AWS Security Group Configuration

| Server | Port | Purpose |
|---|---:|---|
| Jenkins EC2 | 22 | SSH access |
| Jenkins EC2 | 8080 | Jenkins dashboard |
| Application EC2 | 22 | SSH access |
| Application EC2 | 80 | HTTP website access |
| SonarQube EC2 | 22 | SSH access |
| SonarQube EC2 | 9000 | SonarQube dashboard |

SSH access should be restricted to trusted IP addresses and security groups. Service access should follow the required network communication rules.

## 🌐 Access Application

After successful deployment, access the website using:

```text
http://YOUR_APPLICATION_EC2_PUBLIC_IP
```

Jenkins dashboard:

```text
http://YOUR_JENKINS_EC2_PUBLIC_IP:8080
```

SonarQube dashboard:

```text
http://YOUR_SONARQUBE_EC2_PUBLIC_IP:9000
```

Replace the placeholders with your current EC2 public IP addresses.

## 🧪 Docker Management Commands

Check running containers:

```bash
docker ps
```

View Docker images:

```bash
docker images
```

View application logs:

```bash
docker logs project-1-container
```

Restart container:

```bash
docker restart project-1-container
```

Stop container:

```bash
docker stop project-1-container
```

Remove container:

```bash
docker rm -f project-1-container
```

## 📊 Final Pipeline Results

The latest successful Jenkins build demonstrated the following results:

| Pipeline Stage | Status |
|---|---|
| GitHub Checkout | Passed |
| SonarQube Code Analysis | Passed |
| SonarQube Quality Gate | Passed |
| GitHub – Pull Latest Code | Passed |
| Validate Docker Files | Passed |
| Build Docker Image | Passed |
| Trivy Security Scan | Passed |
| Archive Trivy Report | Passed |
| Trivy Security Quality Gate | Passed |
| Deploy Container | Passed |
| Verify Deployment | Passed |

## 🎯 Learning Outcomes

Through this project, I gained practical experience in:

- AWS EC2 provisioning and configuration
- Linux server administration
- Git and GitHub source code management
- Jenkins installation and configuration
- Jenkins Pipeline scripting using Groovy
- SSH authentication between cloud servers
- Docker image creation and container deployment
- Multi-stage Docker builds
- Nginx web server configuration
- Next.js static application deployment
- CI/CD pipeline implementation
- SonarQube code-quality analysis
- SonarQube Quality Gate integration
- Trivy Docker image vulnerability scanning
- Trivy Security Quality Gate integration
- JSON security report generation and archiving
- Automated application deployment on AWS EC2

## 🚧 Future Enhancements

The following features are planned for future development:

- Docker Hub or AWS ECR image publishing
- Multi-environment deployment (Dev, Staging and Production)
- Ansible deployment automation
- Manual approval before production deployment
- Slack or email notifications
- Automated rollback to a previous Docker image
- Jenkins agents and shared libraries
- Nginx reverse proxy with blue-green deployment

## 👩‍💻 Author

**Priya Sanodiya**

GitHub: [Priya-Sanodiya](https://github.com/Priya-Sanodiya)

Project Repository: [Project-1](https://github.com/Priya-Sanodiya/Project-1)

---

⭐ If you find this project useful, feel free to explore the repository and learn from the implementation.

**Project:** Next.js E-Commerce Application with AWS Jenkins CI/CD Deployment, SonarQube Code Analysis and Trivy Security Scanning.