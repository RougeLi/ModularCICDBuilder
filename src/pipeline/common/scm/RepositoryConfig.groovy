package pipeline.common.scm

class RepositoryConfig {
    String name
    String branch
    String url
    String credentialsId
    UserRemoteConfig userRemoteConfig

    RepositoryConfig(String name, String branch, String url, String credentialsId) {
        this.name = name
        this.branch = branch
        this.url = url
        this.credentialsId = credentialsId
        this.userRemoteConfig = new UserRemoteConfig(url, credentialsId)
    }
}
