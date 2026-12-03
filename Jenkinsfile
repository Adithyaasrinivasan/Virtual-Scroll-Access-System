
pipeline {
    agent any

    stages {
        stage('Build') {
            steps {
                sh './gradlew :app:classes'
            }
        }

        stage('Test and Coverage') {
            steps {
                sh './gradlew :app:test :app:jacocoTestReport'
            }
        }
    }

    post {
        always {
            // Publish JUnit test results
            junit allowEmptyResults: true,
                  testResults: 'app/build/test-results/test/*.xml'

            // Publish JaCoCo coverage results
            recordCoverage(
                tools: [[
                    parser: 'JACOCO',
                    pattern: 'app/build/reports/jacoco/test/jacocoTestReport.xml'
                ]],
                sourceDirectories: [[
                    path: 'app/src/main/java'
                ]],
                sourceCodeRetention: 'LAST_BUILD',
                skipPublishingChecks: true
            )

            // Save reports as downloadable artifacts
            archiveArtifacts(
                artifacts: 'app/build/reports/jacoco/test/**',
                allowEmptyArchive: true
            )
        }
    }
}
