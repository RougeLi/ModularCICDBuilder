package pipeline.common.scm

import pipeline.Pipeline

class Git extends Pipeline {

    static void checkout(List<RepositoryConfig> repositories) {
        repositories.each { repositoryConfig ->
            String targetDir = "${env.WORKSPACE}/${repositoryConfig.name}"
            cleanDirectory(targetDir)
            checkout([
                    $class           : 'GitSCM',
                    branches         : [[name: "*/${repositoryConfig.branch}"]],
                    extensions       : [cloneOptionMap],
                    userRemoteConfigs: [repositoryConfig.userRemoteConfig],
            ])
        }
    }

    static void cleanDirectory(String dirPath) {
        if (fileExists(dirPath)) {
            if (isUnix()) {
                sh "rm -rf ${dirPath}"
            } else {
                bat "rmdir /S /Q ${dirPath}"
            }
            echo "Directory deleted: ${dirPath}"
        } else {
            echo "Directory does not exist: ${dirPath}"
        }
    }

    private static Map getCloneOptionMap() {
        return [
                $class : 'CloneOption',
                depth  : 0,
                noTags : false,
                shallow: false,
        ]
    }
}
