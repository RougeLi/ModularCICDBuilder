package pipeline.artifact.build.platform

import pipeline.artifact.build.BuildBase
import pipeline.artifact.docker.BuildWorkflowArgs
import pipeline.artifact.docker.panels.SetImageTag
import pipeline.common.util.Config
import pipeline.flow.actions.Docker
import pipeline.flow.util.ActionFlow

@SuppressWarnings('unused')
class docker extends BuildBase {
    docker(Config config) {
        super(config)
    }

    @Override
    ActionFlow getActionFlow() {
        if (config.DOCKER_IMAGE_NAME_GENERATOR == null) {
            throw new IllegalArgumentException('Docker requires REGISTRY_URL, REPOSITORY_NAME and PROJECT_CODE.')
        }
        config.DOCKER_BUILD_ARGUMENTS = BuildWorkflowArgs.parse(
                config.BUILD_ARGUMENT_LIST, config.REPOSITORY_CONFIG_LIST
        )
        return new Docker(config)
    }

    void platformArgInit() {
        config.BUILD_LABEL = 'docker_build'
        config.PROJECT_LABEL = 'linux'
        settingUIParamProcess()
    }

    private void settingUIParamProcess() {
        ArrayList<String> dockerImages = []
        config.BUILD_ARGUMENT_LIST.each { buildArgument ->
            if (!(buildArgument instanceof Map)) {
                throw new IllegalArgumentException('Each BUILD_ARGUMENT_LIST entry must be a map.')
            }
            if (!buildArgument.containsKey('Image')) {
                return
            }
            String image = buildArgument.Image as String
            dockerImages << image
        }
        new SetImageTag(config, dockerImages).initUIParam()
    }
}
