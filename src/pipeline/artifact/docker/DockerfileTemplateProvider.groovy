package pipeline.artifact.docker

import pipeline.Pipeline
import pipeline.common.util.Config

/**
 * Use the Dynamic Class Loader to load the class.
 */
class DockerfileTemplateProvider extends Pipeline {
    private Config config
    private String templatesPath

    DockerfileTemplateProvider(Config config) {
        this.config = config
    }

    ArrayList<DockerfileTemplate> getTemplates() {
        initTemplatesPath()
        return generateDockerfileTemplates()
    }

    private ArrayList<DockerfileTemplate> generateDockerfileTemplates() {
        ArrayList<DockerfileTemplate> templates = []
        config.DOCKER_BUILD_ARGUMENTS.each { BuildWorkflowArgs buildWorkflowArgs ->
            try {
                templates << generateDockerfileTemplate(buildWorkflowArgs)
            } catch (Exception e) {
                throw generateDockerfileTemplateException(buildWorkflowArgs, e)
            }
        }
        return templates
    }

    private DockerfileTemplate generateDockerfileTemplate(
            BuildWorkflowArgs buildWorkflowArgs
    ) {
        Class templateClass = this.class.classLoader.loadClass(
                getTemplateClassName(buildWorkflowArgs)
        )
        return templateClass.newInstance(
                config,
                buildWorkflowArgs
        ) as DockerfileTemplate
    }

    private String getTemplateClassName(
            BuildWorkflowArgs buildWorkflowArgs
    ) {
        return new StringBuilder(templatesPath)
                .append('.')
                .append(buildWorkflowArgs.dockerfileTemplate)
                .toString()
    }

    private void initTemplatesPath() {
        String thisClassName = this.class.name
        String dockerPackagePath = thisClassName.substring(
                0,
                thisClassName.lastIndexOf('.')
        )
        templatesPath = "${dockerPackagePath}.templates"
    }

    private Exception generateDockerfileTemplateException(
            BuildWorkflowArgs buildWorkflowArgs,
            Exception e
    ) {
        String templateClassName = getTemplateClassName(buildWorkflowArgs)
        String errorMessage = new StringBuilder("ErrorMessage:\n")
                .append("templateClassName: ${templateClassName}\n")
                .append("buildWorkflowArgs: ${buildWorkflowArgs}\n")
                .append(e.toString())
                .toString()
        EchoStep(errorMessage)
        return e
    }
}
