package pipeline.common.scm

import com.cloudbees.groovy.cps.NonCPS

class RepositoryConfig implements Serializable {
    final String scmType
    final String name
    final String branch
    final String url
    final String credentialsId

    private RepositoryConfig(Map source, boolean legacy) {
        scmType = (source.scmType ?: 'GIT').toString().toUpperCase(Locale.ROOT)
        if (scmType != 'GIT') {
            throw new IllegalArgumentException("Unsupported SCM type: ${scmType}")
        }
        // Only the legacy single checkout may use the workspace root.
        name = legacy ? null : source.name
        if (!legacy && (!name || !(name ==~ /[A-Za-z0-9_][A-Za-z0-9_.-]*/) || name.endsWith('.'))) {
            throw new IllegalArgumentException('Repository name must be a single workspace directory name.')
        }
        branch = source.branch?.toString()?.trim()
        url = source.url?.toString()?.trim()
        credentialsId = source.credentialsId?.toString()?.trim()
        if (!branch || !url) {
            throw new IllegalArgumentException("Git branch and url are required for ${name ?: 'legacy checkout'}.")
        }
    }

    @NonCPS
    static ArrayList<RepositoryConfig> fromConfig(Map config, String defaultBranch) {
        boolean legacy = config.containsKey('GIT_URL') || config.containsKey('SCM') ||
                config.containsKey('GIT_CREDENTIALS_ID')
        if (!config.containsKey('BUILD_SCM_CONFIG_LIST')) {
            if (!legacy) {
                return []
            }
            return [new RepositoryConfig([
                    scmType      : config.SCM,
                    url          : config.GIT_URL,
                    branch       : defaultBranch,
                    credentialsId: config.GIT_CREDENTIALS_ID
            ], true)]
        }
        if (legacy) {
            throw new IllegalArgumentException('Use either BUILD_SCM_CONFIG_LIST or legacy Git settings.')
        }
        def sources = config.BUILD_SCM_CONFIG_LIST
        if (!(sources instanceof List) || sources.isEmpty()) {
            throw new IllegalArgumentException('BUILD_SCM_CONFIG_LIST must be a non-empty list.')
        }
        ArrayList<RepositoryConfig> repositories = []
        Set<String> names = new HashSet<>()
        for (def source : sources) {
            if (!(source instanceof Map)) {
                throw new IllegalArgumentException('Each BUILD_SCM_CONFIG_LIST entry must be a map.')
            }
            def repository = new RepositoryConfig(source, false)
            if (!names.add(repository.name.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Duplicate repository name: ${repository.name}")
            }
            repositories << repository
        }
        return repositories
    }

    @NonCPS
    static String directoryFor(List<RepositoryConfig> repositories, String requested) {
        if (requested == null) {
            if (repositories.size() > 1) {
                throw new IllegalArgumentException('Specify Repository when using multiple Git repositories.')
            }
            return repositories ? (repositories[0].name ?: '.') : '.'
        }
        for (RepositoryConfig repository : repositories) {
            if (repository.name == requested) {
                return repository.name
            }
        }
        throw new IllegalArgumentException("Unknown Repository: ${requested}")
    }

    LinkedHashMap getCheckoutArguments() {
        return [
                $class           : 'GitSCM',
                branches         : [[name: "*/${branch}".toString()]],
                extensions       : [[$class: 'CloneOption', depth: 0, noTags: false, shallow: false]],
                userRemoteConfigs: [new UserRemoteConfig(url, credentialsId).toMap()]
        ]
    }
}
