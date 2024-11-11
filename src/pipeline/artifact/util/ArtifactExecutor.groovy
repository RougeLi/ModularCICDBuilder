package pipeline.artifact.util

import pipeline.artifact.build.BuildBase
import pipeline.artifact.build.Util
import pipeline.artifact.build.BuildPlatform
import pipeline.common.constants.WorkflowType
import pipeline.flow.CustomActionFlow
import pipeline.common.util.BaseExecutor
import pipeline.common.util.Config
import pipeline.common.util.StrategyTuple
import pipeline.flow.util.ActionFlow

class ArtifactExecutor extends BaseExecutor {
    private Closure buildFlowClosure = null

    ArtifactExecutor(Config config) {
        super(config)
    }

    void executeBuildFlow() {
        if (config.SKIP_ALL_FLOW) {
            EchoStep('Build process skipped: Job parameters indicate full skip.')
            return
        }
        if (isSkipBuildProcess) {
            EchoStep('Build process bypassed as per configuration settings.')
            return
        }
        if (!config.DO_BUILD_HANDLER.doBuild) {
            EchoStep('Build process not triggered: ' +
                    'Jenkinsfile configuration prevents build.')
            return
        }
        if (buildFlowClosure == null) {
            String errorMessage = 'Error: BUILD_PLATFORM is not specified. ' +
                    "Platform: ${config.BUILD_PLATFORM}"
            throw new Exception(getStepStage(errorMessage))
        }
        if (config.BUILD_NODE == null) {
            String errorMessage = "Error: BUILD_NODE is not defined."
            throw new Exception(getStepStage(errorMessage))
        }
        node(config.BUILD_NODE, buildFlowClosure)
    }

    void executeDeployFlow() {
        if (config.SKIP_ALL_FLOW) {
            EchoStep('Deployment process skipped: ' +
                    'Job parameters indicate full skip.')
            return
        }
        if (isSkipDeployProcess) {
            EchoStep('Deployment process bypassed as per configuration settings.')
            return
        }
        ArrayList<StrategyTuple> strategyList = Manager.getStrategyList(config)
        if (strategyList.isEmpty()) {
            EchoStep('No strategies found for deployment. Exiting process.')
            return
        }
        strategyList.each { StrategyTuple strategy ->
            new CustomActionFlow(config, strategy.stageDataList).main()
        }
    }

    void catchException(Throwable e) {
        echoException(e)
        currentBuild.result = 'FAILURE'
    }

    void setupJobConfigureProcess() {
        unityBasicConfigure()
        setupBuildConfigure()
        setupDeployConfigure()
        settingConfigure()
    }

    private void setupBuildConfigure() {
        if (isSkipBuildProcess) {
            return
        }

        // todo 定義job配置過程中，不應該同時去定義build階段需要的階段清單與節點
        buildPlatformInitial()
        buildNodeListInitial()

        buildTypeInitial()
    }

    private boolean getIsSkipBuildProcess() {
        return !(config.WORK_FLOW == WorkflowType.Build ||
                config.WORK_FLOW == WorkflowType.Dev)
    }

    /**
     * Build Platform初始化
     */
    private void buildPlatformInitial() {
        Class buildPlatformClass = BuildPlatform.getBuildPlatformClass(
                config.BUILD_PLATFORM
        )
        BuildBase buildPlatform = buildPlatformClass.newInstance(config)
        buildPlatform.main()
        ActionFlow flow = buildPlatform.getActionFlow()
        buildFlowClosure = flow ? { flow.main() } : null
    }

    /**
     * Build Node List初始化
     */
    private void buildNodeListInitial() {
        if (config.BUILD_LABEL == null && config.PROJECT_LABEL == null) {
            config.NODE_LIST = []
            EchoStep('No BUILD_LABEL and PROJECT_LABEL')
            return
        }
        StringBuilder regexBuilder = new StringBuilder()
        regexBuilder.append(".*(")
        if (config.BUILD_LABEL != null) {
            regexBuilder.append(config.BUILD_LABEL)
        }
        if (config.PROJECT_LABEL != null) {
            if (config.BUILD_LABEL != null) {
                regexBuilder.append("|")
            }
            regexBuilder.append(config.PROJECT_LABEL)
        }
        regexBuilder.append(").*")
        String nodeLabelRegex = regexBuilder.toString()
        EchoStep("Node Label Regex: ${nodeLabelRegex}")
        List<String> BuildNodes = Util.searchNodeByLabel(nodeLabelRegex)
        BuildNodes.add(0, 'Default')
        config.NODE_LIST = BuildNodes
        EchoStep("Available Build Nodes: ${config.NODE_LIST}")
    }

    private buildTypeInitial() {
        new BuildTypeInitializer(config).initialize()
    }

    private void setupDeployConfigure() {
        if (isSkipDeployProcess) {
            return
        }
        Manager.setupUI(config)
    }

    private boolean getIsSkipDeployProcess() {
        return !(config.WORK_FLOW == WorkflowType.Deploy ||
                config.WORK_FLOW == WorkflowType.Dev)
    }

    private void unityBasicConfigure() {
        config.CONFIGURE_PROPERTIES << disableConcurrentBuilds()
        config.CONFIGURE_PROPERTIES << buildDiscarder(logRotator(logRotatorArgMap))
    }

    private static LinkedHashMap getLogRotatorArgMap() {
        LinkedHashMap logRotatorArg = [:]
        logRotatorArg['artifactDaysToKeepStr'] = ''
        logRotatorArg['artifactNumToKeepStr'] = '11'
        logRotatorArg['daysToKeepStr'] = ''
        logRotatorArg['numToKeepStr'] = '11'
        return logRotatorArg
    }
}
