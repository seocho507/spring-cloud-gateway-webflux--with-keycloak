pipeline {
    agent any
    
    environment {
        REGISTRY = 'your-registry.com'
        IMAGE_NAME = 'msa-gateway'
        BUILD_ENV = getBuildEnvironment()
        DOCKER_CREDENTIALS = credentials('docker-registry-credentials')
        KUBECONFIG = credentials('kubeconfig')
    }
    
    stages {
        stage('Checkout') {
            steps {
                checkout scm
                script {
                    env.GIT_COMMIT = sh(returnStdout: true, script: 'git rev-parse HEAD').trim()
                    env.GIT_BRANCH = sh(returnStdout: true, script: 'git rev-parse --abbrev-ref HEAD').trim()
                    env.BUILD_TIMESTAMP = sh(returnStdout: true, script: 'date -Iseconds').trim()
                    env.IMAGE_TAG = "${env.BUILD_ENV}-${env.BUILD_NUMBER}-${env.GIT_COMMIT.take(8)}"
                }
            }
        }
        
        stage('Load Environment Variables') {
            steps {
                script {
                    // 환경별 변수 로드
                    def envVars = loadEnvironmentVariables(env.BUILD_ENV)
                    envVars.each { key, value ->
                        env[key] = value
                    }
                }
            }
        }
        
        stage('Test') {
            steps {
                dir('gateway') {
                    sh '''
                        chmod +x gradlew
                        ./gradlew clean test --no-daemon
                    '''
                }
            }
            post {
                always {
                    publishTestResults testResultsPattern: 'gateway/build/test-results/**/*.xml'
                    publishHTML([
                        allowMissing: false,
                        alwaysLinkToLastBuild: false,
                        keepAll: true,
                        reportDir: 'gateway/build/reports/tests/test',
                        reportFiles: 'index.html',
                        reportName: 'Test Report'
                    ])
                }
            }
        }
        
        stage('Build Docker Image') {
            steps {
                script {
                    def image = docker.build(\n                        \"${REGISTRY}/${IMAGE_NAME}:${env.IMAGE_TAG}\",\n                        \"\"\"\n                        --build-arg BUILD_ENV=${env.BUILD_ENV} \\\n                        --build-arg APP_VERSION=${env.IMAGE_TAG} \\\n                        --build-arg BUILD_TIMESTAMP=\"${env.BUILD_TIMESTAMP}\" \\\n                        --build-arg GIT_COMMIT=${env.GIT_COMMIT} \\\n                        --build-arg GIT_BRANCH=${env.GIT_BRANCH} \\\n                        -f gateway/Dockerfile.ci gateway\n                        \"\"\"\n                    )\n                    \n                    // 이미지를 레지스트리에 푸시\n                    docker.withRegistry(\"https://${REGISTRY}\", env.DOCKER_CREDENTIALS) {\n                        image.push()\n                        image.push('latest')\n                    }\n                }\n            }\n        }\n        \n        stage('Security Scan') {\n            steps {\n                script {\n                    sh \"\"\"\n                        docker run --rm -v /var/run/docker.sock:/var/run/docker.sock \\\n                        aquasec/trivy:latest image \\\n                        --exit-code 1 \\\n                        --severity HIGH,CRITICAL \\\n                        --format json \\\n                        --output trivy-report.json \\\n                        ${REGISTRY}/${IMAGE_NAME}:${env.IMAGE_TAG}\n                    \"\"\"\n                }\n            }\n            post {\n                always {\n                    archiveArtifacts artifacts: 'trivy-report.json', fingerprint: true\n                }\n            }\n        }\n        \n        stage('Deploy to Development') {\n            when {\n                branch 'develop'\n            }\n            steps {\n                deployToEnvironment('development')\n            }\n        }\n        \n        stage('Deploy to Staging') {\n            when {\n                anyOf {\n                    branch 'main'\n                    branch 'release/*'\n                }\n            }\n            steps {\n                deployToEnvironment('staging')\n            }\n        }\n        \n        stage('Deploy to Production') {\n            when {\n                allOf {\n                    branch 'main'\n                    expression { return params.DEPLOY_TO_PRODUCTION == true }\n                }\n            }\n            steps {\n                script {\n                    input message: 'Deploy to Production?', \n                          ok: 'Deploy',\n                          submitterParameter: 'APPROVER'\n                    deployToEnvironment('production')\n                }\n            }\n        }\n    }\n    \n    post {\n        always {\n            cleanWs()\n        }\n        failure {\n            emailext (\n                subject: \"Build Failed: ${env.JOB_NAME} - ${env.BUILD_NUMBER}\",\n                body: \"\"\"Build failed for ${env.JOB_NAME} - ${env.BUILD_NUMBER}\n                \n                Branch: ${env.GIT_BRANCH}\n                Commit: ${env.GIT_COMMIT}\n                \n                Check console output at: ${env.BUILD_URL}\n                \"\"\",\n                to: \"${env.CHANGE_AUTHOR_EMAIL}\",\n                recipientProviders: [developers(), requestor()]\n            )\n        }\n        success {\n            slackSend (\n                color: 'good',\n                message: \"✅ Build Success: ${env.JOB_NAME} - ${env.BUILD_NUMBER}\\n\" +\n                        \"Environment: ${env.BUILD_ENV}\\n\" +\n                        \"Image: ${REGISTRY}/${IMAGE_NAME}:${env.IMAGE_TAG}\"\n            )\n        }\n    }\n}\n\n// Helper Functions\ndef getBuildEnvironment() {\n    if (env.BRANCH_NAME == 'main') {\n        return 'production'\n    } else if (env.BRANCH_NAME == 'develop') {\n        return 'staging'\n    } else if (env.BRANCH_NAME.startsWith('release/')) {\n        return 'staging'\n    } else {\n        return 'development'\n    }\n}\n\ndef loadEnvironmentVariables(environment) {\n    def envVars = [:]\n    \n    // Load from Jenkins credentials based on environment\n    switch(environment) {\n        case 'production':\n            envVars = [\n                'SPRING_PROFILES_ACTIVE': 'production',\n                'REDIS_HOST': 'redis-prod.internal',\n                'KEYCLOAK_ISSUER_URI': 'https://auth.yourdomain.com/realms/msa-realm',\n                'GATEWAY_BASE_URL': 'https://api.yourdomain.com'\n            ]\n            // Load production secrets\n            withCredentials([\n                string(credentialsId: 'prod-redis-password', variable: 'REDIS_PASSWORD'),\n                string(credentialsId: 'prod-keycloak-secret', variable: 'KEYCLOAK_CLIENT_SECRET'),\n                string(credentialsId: 'prod-google-client-id', variable: 'GOOGLE_CLIENT_ID'),\n                string(credentialsId: 'prod-google-client-secret', variable: 'GOOGLE_CLIENT_SECRET')\n            ]) {\n                envVars['REDIS_PASSWORD'] = env.REDIS_PASSWORD\n                envVars['KEYCLOAK_CLIENT_SECRET'] = env.KEYCLOAK_CLIENT_SECRET\n                envVars['GOOGLE_CLIENT_ID'] = env.GOOGLE_CLIENT_ID\n                envVars['GOOGLE_CLIENT_SECRET'] = env.GOOGLE_CLIENT_SECRET\n            }\n            break\n            \n        case 'staging':\n            envVars = [\n                'SPRING_PROFILES_ACTIVE': 'staging',\n                'REDIS_HOST': 'redis-staging.internal',\n                'KEYCLOAK_ISSUER_URI': 'https://auth-staging.yourdomain.com/realms/msa-realm',\n                'GATEWAY_BASE_URL': 'https://api-staging.yourdomain.com'\n            ]\n            // Load staging secrets\n            withCredentials([\n                string(credentialsId: 'staging-redis-password', variable: 'REDIS_PASSWORD'),\n                string(credentialsId: 'staging-keycloak-secret', variable: 'KEYCLOAK_CLIENT_SECRET')\n            ]) {\n                envVars['REDIS_PASSWORD'] = env.REDIS_PASSWORD\n                envVars['KEYCLOAK_CLIENT_SECRET'] = env.KEYCLOAK_CLIENT_SECRET\n            }\n            break\n            \n        case 'development':\n            envVars = [\n                'SPRING_PROFILES_ACTIVE': 'development',\n                'REDIS_HOST': 'redis-dev.internal',\n                'REDIS_PASSWORD': 'dev-password',\n                'KEYCLOAK_ISSUER_URI': 'http://keycloak-dev:8080/realms/msa-realm',\n                'GATEWAY_BASE_URL': 'http://localhost:8080'\n            ]\n            break\n    }\n    \n    return envVars\n}\n\ndef deployToEnvironment(environment) {\n    script {\n        echo \"Deploying to ${environment}\"\n        \n        // Kubernetes deployment\n        sh \"\"\"\n            helm upgrade --install msa-gateway-${environment} ./helm/msa-gateway \\\n                --namespace ${environment} \\\n                --set image.repository=${REGISTRY}/${IMAGE_NAME} \\\n                --set image.tag=${env.IMAGE_TAG} \\\n                --set environment=${environment} \\\n                --values ./helm/msa-gateway/values-${environment}.yaml\n        \"\"\"\n        \n        // Wait for deployment to be ready\n        sh \"\"\"\n            kubectl rollout status deployment/msa-gateway-${environment} -n ${environment} --timeout=300s\n        \"\"\"\n        \n        echo \"✅ Successfully deployed to ${environment}\"\n    }\n}"