package pipeline.stage.flow

import net.sf.json.groovy.JsonSlurper
import org.jenkinsci.plugins.gwt.GenericCause
import pipeline.common.util.Config
import pipeline.stage.util.FlowStage

class ReceiveWebhook extends FlowStage {
    String stageDescribe = 'Receive Webhook'

    void main(Config config) {
        def genericCause = currentBuild.rawBuild.getCause(GenericCause)
        def postContentMap = [:]
        postContentMap << new JsonSlurper().parseText(genericCause.postContent)
    }
}
