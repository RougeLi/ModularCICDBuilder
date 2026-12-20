package pipeline.common.scm

class UserRemoteConfig {
    String url
    String credentialsId
    String name
    String refspec

    UserRemoteConfig(
            String url,
            String credentialsId = null,
            String name = 'origin',
            String refspec = '+refs/heads/*:refs/remotes/origin/*'
    ) {
        this.url = url
        this.credentialsId = credentialsId
        this.name = name
        this.refspec = refspec
    }

    LinkedHashMap toMap() {
        LinkedHashMap remote = [url: url, name: name, refspec: refspec]
        if (credentialsId) {
            remote.credentialsId = credentialsId
        }
        return remote
    }
}
