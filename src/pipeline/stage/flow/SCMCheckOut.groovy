package pipeline.stage.flow

import pipeline.common.scm.RepositoryConfig
import pipeline.common.util.Config
import pipeline.stage.util.FlowStage

class SCMCheckOut extends FlowStage {
    String stageDescribe = 'SCM Checkout'

    void main(Config config) {
        performCheckout(config.REPOSITORY_CONFIG_LIST)
    }

    static void performCheckout(List<RepositoryConfig> repositories) {
        for (RepositoryConfig repository : repositories) {
            if (repository.name == null) {
                checkout(repository.checkoutArguments)
                continue
            }
            dir(repository.name) {
                deleteDir()
                checkout(repository.checkoutArguments)
            }
        }
    }
}
