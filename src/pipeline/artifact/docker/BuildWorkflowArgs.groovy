package pipeline.artifact.docker

import com.cloudbees.groovy.cps.NonCPS
import pipeline.common.scm.RepositoryConfig

class BuildWorkflowArgs implements Serializable {
    private static final String IMAGE = EBuildWorkflowArgKey.Image.name()
    private static final String REPOSITORY = EBuildWorkflowArgKey.Repository.name()
    private static final String TEMPLATE = EBuildWorkflowArgKey.DockerfileTemplate.name()
    private static final String CONFIG_FILE = EBuildWorkflowArgKey.ConfigFile.name()
    private static final String DOCKERFILE = EBuildWorkflowArgKey.Dockerfile.name()
    private static final String CUSTOM_DOCKERFILE = 'CustomTemplate'
    private String image
    private String dockerfileTemplate
    private String configFile
    private String dockerfile
    final String buildContext

    BuildWorkflowArgs(LinkedHashMap buildWorkflowArgs, List<RepositoryConfig> repositories = []) {
        buildContext = RepositoryConfig.directoryFor(repositories, buildWorkflowArgs[REPOSITORY])
        initImage(buildWorkflowArgs)
        initConfigFile(buildWorkflowArgs)
        initTemplateInfo(buildWorkflowArgs)
    }

    static List<BuildWorkflowArgs> parse(List arguments, List<RepositoryConfig> repositories) {
        if (!arguments) {
            throw new IllegalArgumentException('Docker requires a non-empty BUILD_ARGUMENT_LIST.')
        }
        Set<String> images = new HashSet<>()
        List<BuildWorkflowArgs> builds = []
        for (def argument : arguments) {
            def build = new BuildWorkflowArgs(argument, repositories)
            if (!images.add(build.image.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Duplicate Docker image: ${build.image}")
            }
            builds << build
        }
        return builds
    }

    String getImage() {
        return image
    }

    String getDockerfileTemplate() {
        return dockerfileTemplate
    }

    String getConfigFile() {
        return configFile
    }

    String getDockerfile() {
        return dockerfile
    }

    @NonCPS
    private void initImage(LinkedHashMap buildWorkflowArgs) {
        String image = buildWorkflowArgs[IMAGE]
        if (!image || !(image ==~ /[A-Za-z0-9][A-Za-z0-9._-]*/)) {
            throw new IllegalArgumentException('Image must be a single Docker image name.')
        }
        this.image = image
    }

    @NonCPS
    private void initConfigFile(LinkedHashMap buildWorkflowArgs) {
        String configFile = buildWorkflowArgs[CONFIG_FILE]
        if (configFile != null && configFile.split(/\./).size() > 2) {
            throw new Exception('ConfigFile is null or invalid.')
        }
        this.configFile = configFile
    }

    @NonCPS
    private void initTemplateInfo(LinkedHashMap buildWorkflowArgs) {
        String dockerfileTemplate = buildWorkflowArgs[TEMPLATE]
        //noinspection GroovyFallthrough
        switch (dockerfileTemplate) {
            case null:
            case CUSTOM_DOCKERFILE:
                String dockerfile = buildWorkflowArgs[DOCKERFILE]
                if (dockerfile == null || dockerfile.isEmpty()) {
                    throw new Exception('Dockerfile is null or empty.')
                }
                this.dockerfileTemplate = CUSTOM_DOCKERFILE
                this.dockerfile = dockerfile
                break
            default:
                if (dockerfileTemplate.split(/\./).size() > 2) {
                    throw new Exception('DockerfileTemplate is null or invalid.')
                }
                this.dockerfileTemplate = dockerfileTemplate
        }
    }
}
