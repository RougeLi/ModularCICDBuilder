package pipeline.common.util

import com.cloudbees.groovy.cps.NonCPS
import pipeline.artifact.docker.BuildWorkflowArgs
import pipeline.artifact.docker.DockerImageNameGenerator
import pipeline.artifact.util.DoBuildHandler
import pipeline.common.constants.WorkflowType
import pipeline.common.consul.ConsulKVBaseInfo
import pipeline.common.scm.RepositoryConfig

class Config extends ConfigMethods {
    // Parameters passed in from outside.
    public static String JOB_PURPOSE
    public static String PROJECT_CODE

    // Build Parameters passed in from outside.
    public static String BUILD_TYPE // BuildTypeLabel optional
    public static String BUILD_PLATFORM // from the pipeline.artifact.build.platform.*
    public static ArrayList<LinkedHashMap> BUILD_SCM_CONFIG_LIST
    public static ArrayList<LinkedHashMap> BUILD_ARGUMENT_LIST

    // Deploy Parameters passed in from outside.
    public static String MODULE
    public static LinkedHashMap<Serializable, Serializable> MODULE_ARGUMENT

    // Program control flow using parameters.
    public static int PIPELINE_TIMEOUT = 0
    public static String JOB_STATUS
    public static WorkflowType WORK_FLOW
    public static boolean WEBHOOK_MODE = false
    public static boolean SKIP_ALL_FLOW = false
    public static ArrayList<RepositoryConfig> REPOSITORY_CONFIG_LIST = []
    public List<BuildWorkflowArgs> DOCKER_BUILD_ARGUMENTS
    public static String BUILD_LABEL
    public static String PROJECT_LABEL
    public static String BUILD_NODE
    public static String DEPLOY_NODE
    public static ArrayList NODE_LIST
    public static String BUILD_CAUSE
    public static ProjectInfraState PROJECT_INFRA_STATE
    public static LinkedHashSet<String> EXTRA_JENKINS_CREDENTIAL_LIST = []

    /**
     * Defines a list of parameters and properties for configuring the Jenkins job.
     * The items in the list are of type
     * org.jenkinsci.plugins.workflow.cps.UninstantiatedDescribableWithInterpolation.
     */
    public static ArrayList CONFIGURE_PROPERTIES = []
    /**
     * Defines a list of properties for configuring the Jenkins job.
     */
    public static ArrayList CONFIGURE_PARAMETERS = []

    // Define the structure
    public static DoBuildHandler DO_BUILD_HANDLER
    public static String CRON_EXPRESSION
    public static ConsulKVBaseInfo CONSUL_KV
    public static String SSH_REMOTE_USER_NAME
    public static String SSH_REMOTE_PASSWORD
    public static ArrayList SSH_REMOTE_CREDENTIAL
    public static DockerImageNameGenerator DOCKER_IMAGE_NAME_GENERATOR

    Config(LinkedHashMap config) {
        super(config)
    }

    @NonCPS
    String getDeployDirectory() {
        return RepositoryConfig.directoryFor(REPOSITORY_CONFIG_LIST, MODULE_ARGUMENT?.Repository)
    }
}
