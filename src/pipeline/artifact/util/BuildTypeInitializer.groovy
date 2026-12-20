package pipeline.artifact.util

import pipeline.Pipeline
import pipeline.common.constants.BuildCauseType
import pipeline.common.ui.panels.BuildNode
import pipeline.common.util.Config

class BuildTypeInitializer extends Pipeline implements IInitializeProcessData {
    private static final String USER_ID_CAUSE = 'UserIdCause'
    private Config config

    BuildTypeInitializer(Config config) {
        this.config = config
    }

    void initialize() {
        config.DO_BUILD_HANDLER.main(config)
        initializeBuildCause()
        new BuildNode(config).initUIParam()
    }

    private void initializeBuildCause() {
        if (isManualBuildTriggered()) {
            EchoStep('Manual establishment.')
            config.BUILD_CAUSE = BuildCauseType.MANUAL
        } else {
            EchoStep('automatic trigger.')
            config.BUILD_CAUSE = BuildCauseType.TRIGGER
        }
    }

    private boolean isManualBuildTriggered() {
        try {
            def causes = currentBuild?.rawBuild?.getCauses()
            if (causes &&
                    causes.get(0)
                            .toString()
                            .contains(USER_ID_CAUSE)
            ) {
                return true
            }
        } catch (Exception e) {
            EchoStep("Error determining build trigger: ${e}")
        }
        return false
    }
}
