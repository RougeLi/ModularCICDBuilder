import jenkinsscript.JenkinsScript
import pipeline.common.util.Config

static Config getConfig(Script script, Closure body) {
    JenkinsScript.setJenkinsMode(script)
    LinkedHashMap bodyToMap = [:]
    body.resolveStrategy = Closure.DELEGATE_FIRST
    body.delegate = bodyToMap
    body()
    def config = new Config(bodyToMap)
    config.initialize()
    return config
}
