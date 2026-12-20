import com.cloudbees.groovy.cps.NonCPS
import hudson.plugins.git.BranchSpec
import hudson.plugins.git.UserRemoteConfig
import hudson.plugins.git.extensions.impl.CloneOption
import org.jenkinsci.plugins.structs.describable.DescribableModel
import pipeline.artifact.build.Util
import pipeline.artifact.cd.DeploymentConfigManager
import pipeline.artifact.docker.BuildWorkflowArgs
import pipeline.common.scm.RepositoryConfig
import pipeline.common.util.Config
import pipeline.stage.flow.SCMCheckOut

// Delegate only checkout and workspace I/O to local files. Never run a pipeline shell command.
class LocalJob extends ModularArtifactPipeline {
    File fixtures
    File workspace
    File current
    def params = [SELECT_BUILD_NODE: 'Default', DoBuild: true, 'SET_CUSTOM_TAG=web': 'none', 'SET_CUSTOM_TAG=api': 'v1']
    def env = new Expando(BRANCH_NAME: 'main', JOB_BASE_NAME: 'dev', REGISTRY_URL: 'registry.test', REPOSITORY_NAME: 'images')
    def currentBuild = null
    List stages = []
    List commands = []
    List nodes = []
    List cleaned = []
    List checkouts = []
    List configured = []

    void echo(String message) {
        assert !message.contains('fixture-id')
        assert !message.contains('FROM scratch')
    }
    void error(String message) { throw new IllegalStateException(message) }
    void stage(String name, Closure body) { stages << name; body() }
    void node(String name, Closure body) { nodes << name; body() }
    void timeout(Map settings, Closure body) { body() }
    void timestamps(Closure body) { body() }
    def disableConcurrentBuilds() { [:] }
    def logRotator(Map options) { options }
    def buildDiscarder(Map options) { options }
    def parameters(List values) { values }
    void properties(List values) { configured.addAll(values) }
    def string(Map args) { args }
    def booleanParam(Map args) { args }
    def choice(Map args) { args }
    String sh(Map args) { commands << args.script; return '' }

    void dir(String name, Closure body) {
        current = new File(workspace, name).canonicalFile
        try { body() } finally { current = workspace }
    }

    void deleteDir() {
        assert current.parentFile == workspace
        cleaned << current.name
        assert current.deleteDir()
    }

    void checkout(Map scm) {
        assert scm.$class == 'GitSCM'
        assert scm.userRemoteConfigs.size() == 1
        verifyPluginArguments(scm)
        Map remote = scm.userRemoteConfigs[0]
        assert new File(remote.url).canonicalFile.parentFile == fixtures
        assert remote.name == 'origin'
        assert remote.refspec == '+refs/heads/*:refs/remotes/origin/*'
        String branch = scm.branches[0].name
        assert branch.startsWith('*/')
        checkouts << [branch, remote.credentialsId]
        def clone = ['git', 'clone', '-q', '--branch', branch.substring(2), remote.url, current.path].execute()
        assert clone.waitFor() == 0 : clone.err.text
    }

    @NonCPS
    private static void verifyPluginArguments(Map scm) {
        def remote = new DescribableModel(UserRemoteConfig).instantiate(scm.userRemoteConfigs[0])
        def branch = new DescribableModel(BranchSpec).instantiate(scm.branches[0])
        Map options = new LinkedHashMap(scm.extensions[0])
        assert options.remove('$class') == 'CloneOption'
        def clone = new DescribableModel(CloneOption).instantiate(options)
        assert !clone.shallow
        assert remote.credentialsId == scm.userRemoteConfigs[0].credentialsId
        assert branch.matches("origin/${scm.branches[0].name.substring(2)}")
        assert !branch.matches('origin/unrelated')
    }

    String readFile(String path) {
        File file = new File(path)
        return (file.absolute ? file : new File(current, path)).text
    }

    void writeFile(Map args) { new File(current, args.file).text = args.text }
    boolean fileExists(String path) { new File(path).exists() }
}

void rejects(Closure code) {
    try {
        code()
        assert false : 'Expected invalid input to be rejected'
    } catch (IllegalArgumentException expected) {
        assert expected.message
    }
}

def fixtures = new File(args[0]).canonicalFile
def scenario = args[1]
def workspace = new File(fixtures, "job-$scenario")
assert workspace.mkdir()
def job = new LocalJob(fixtures: fixtures, workspace: workspace, current: workspace)
job.env.WORKSPACE = workspace.path
Util.metaClass.'static'.searchNodeByLabel = { def pattern -> ['builder'] }
def front = [scmType: 'git', name: 'frontend', branch: 'feature/web', url: "$fixtures/frontend", credentialsId: 'fixture-id']
def back = [name: 'backend', branch: 'main', url: "$fixtures/backend"]

if (scenario == 'registry-precedence') {
    job.env.GCP_REGISTRY_URL = 'legacy.test'
    job.env.DOCKER_ROUTER = 'legacy-images'
    def config = GenerateModularConfig.getConfig(job) {
        PROJECT_CODE = 'example'
        REGISTRY_URL = 'pipeline.test'
    }
    // Explicit Jenkinsfile registry, current Jenkins repository name, no legacy values.
    assert config.DOCKER_IMAGE_NAME_GENERATOR.getDockerImage('api') == 'pipeline.test/images/example/dev/api'
} else if (scenario == 'invalid') {
    for (badName in ['', '..', '.', '.git', '/tmp', 'path/repo', 'a\\b', 'a b', 'x;', 'x.']) {
        rejects { RepositoryConfig.fromConfig([BUILD_SCM_CONFIG_LIST: [front + [name: badName]]], null) }
    }
    for (badList in [null, [], 'git', [false], [front, front + [name: 'Frontend']],
                     [back + [branch: ' ']], [front + [url: '']], [front + [scmType: 'SVN']]]) {
        rejects { RepositoryConfig.fromConfig([BUILD_SCM_CONFIG_LIST: badList], null) }
    }
    rejects { RepositoryConfig.fromConfig([BUILD_SCM_CONFIG_LIST: [back], GIT_URL: back.url], 'main') }
    def repos = RepositoryConfig.fromConfig([BUILD_SCM_CONFIG_LIST: [front, back]], null)
    assert !repos[1].checkoutArguments.userRemoteConfigs[0].containsKey('credentialsId')
    assert RepositoryConfig.directoryFor([repos[1]], null) == 'backend'
    assert RepositoryConfig.directoryFor([], null) == '.'
    rejects { RepositoryConfig.directoryFor(repos, null) }
    rejects { RepositoryConfig.directoryFor(repos, '../frontend') }
    def image = [Image: 'web', Dockerfile: 'Dockerfile', Repository: 'frontend']
    rejects { BuildWorkflowArgs.parse([image, image + [Repository: 'backend']], repos) }
    rejects { BuildWorkflowArgs.parse([image + [Image: '../web']], repos) }
    try {
        job.call {
            JOB_PURPOSE = 'Build'
            BUILD_PLATFORM = 'docker'
            PROJECT_CODE = 'example'
            DO_BUILD = true
            BUILD_SCM_CONFIG_LIST = [front, back]
            BUILD_ARGUMENT_LIST = [image + [Repository: 'missing']]
        }
        assert false
    } catch (IllegalStateException expected) {
        assert expected.message.contains('Unknown Repository: missing')
    }
    assert !job.cleaned && !job.checkouts && !job.commands
} else if (scenario == 'invalid-deploy') {
    try {
        job.call {
            JOB_PURPOSE = 'Dev'
            PROJECT_CODE = 'example'
            BUILD_PLATFORM = 'docker'
            DO_BUILD = true
            BUILD_SCM_CONFIG_LIST = [front, back]
            BUILD_ARGUMENT_LIST = [[Image: 'web', Repository: 'frontend', Dockerfile: 'Dockerfile']]
            MODULE = 'DockerCompose'
            MODULE_ARGUMENT = [Repository: 'invalid-deployment-source']
        }
        assert false
    } catch (IllegalStateException expected) {
        assert expected.message.contains('Unknown Repository: invalid-deployment-source')
    }
    assert !job.nodes && !job.cleaned && !job.checkouts && !job.commands
} else if (scenario == 'legacy') {
    job.env = new Expando(
            BRANCH_NAME: 'main', JOB_BASE_NAME: 'dev', WORKSPACE: workspace.path,
            GCP_REGISTRY_URL: 'registry.test', DOCKER_ROUTER: 'images'
    )
    job.call {
        JOB_PURPOSE = 'Build'
        PROJECT_CODE = 'example'
        BUILD_PLATFORM = 'docker'
        DO_BUILD = true
        SCM = 'GIT'
        GIT_URL = back.url
        GIT_CREDENTIALS_ID = 'fixture-id'
        BUILD_WORK_FLOW_ARGS_LIST = [[Image: 'api', Dockerfile: 'Dockerfile']]
        MODULE_ARG_MAP = [sample: 'old']
    }
    assert Config.MODULE_ARGUMENT == [sample: 'old']
    assert !job.cleaned && job.checkouts == [['*/main', 'fixture-id']]
    assert job.commands[0] == 'docker build -t registry.test/images/example/dev/api:latest ' +
            '-t registry.test/images/example/dev/api:v1 -f api_Dockerfile .'
    assert job.commands.last() == 'docker push registry.test/images/example/dev/api:v1'
    assert new File(workspace, 'api_Dockerfile').text.contains('# backend')
} else if (scenario == 'deploy') {
    def config = GenerateModularConfig.getConfig(job) {
        JOB_PURPOSE = 'Deploy'
        BUILD_SCM_CONFIG_LIST = [front, back]
        MODULE_ARGUMENT = [Repository: 'backend']
    }
    new SCMCheckOut().entryDeployMode().run(config)
    assert !job.stages && job.checkouts == [['*/feature/web', 'fixture-id'], ['*/main', null]]
    def reader = new DeploymentConfigManager('ComposeService', config.deployDirectory)
    assert reader.getFileContent('Dockerfile', true).contains('# backend')
    assert reader.getFileContent('build.env').contains('FROM_IMAGE=node:20')
    assert reader.getFilePath('Dockerfile') == "$workspace/backend/Dockerfile"
    rejects { reader.getFileContent('../frontend/Dockerfile', true) }
} else {
    new File(workspace, 'keep').text = 'keep'
    assert new File(workspace, 'frontend').mkdir()
    new File(workspace, 'frontend/stale').text = 'stale'
    if (scenario == 'first-run') { job.params.clear() }
    job.call {
        JOB_PURPOSE = 'Build'
        PROJECT_CODE = 'example'
        BUILD_PLATFORM = 'docker'
        BUILD_NODE = 'builder'
        DO_BUILD = scenario != 'disabled'
        BUILD_SCM_CONFIG_LIST = [front, back]
        BUILD_ARGUMENT_LIST = [
            [Image: 'web', Repository: 'frontend', DockerfileTemplate: 'next_js.StandaloneTemplate', ConfigFile: 'build.env'],
            [Image: 'api', Repository: 'backend', Dockerfile: 'Dockerfile']
        ]
    }
    assert job.configured.last()*.name == ['SET_CUSTOM_TAG=web', 'SET_CUSTOM_TAG=api', 'DoBuild', 'SELECT_BUILD_NODE']
    assert new File(workspace, 'keep').text == 'keep'
    if (scenario in ['first-run', 'disabled']) {
        assert job.stages.contains('Reset UI Parameters') == (scenario == 'first-run')
        assert !job.nodes && !job.cleaned && !job.checkouts && !job.commands
    } else {
        assert job.nodes == ['builder']
        assert job.stages == ['Job Configuration Confirmation', 'SCM Checkout', 'Prepare Docker Build', 'Docker Build', 'Docker Image Push']
        assert job.cleaned == ['frontend', 'backend']
        assert job.checkouts == [['*/feature/web', 'fixture-id'], ['*/main', null]]
        assert !new File(workspace, 'frontend/stale').exists()
        assert new File(workspace, 'frontend/Dockerfile').text.contains('# frontend')
        assert new File(workspace, 'frontend/web_Dockerfile').text.contains('FROM node:20 AS base')
        assert new File(workspace, 'backend/api_Dockerfile').text.contains('# backend')
        assert job.commands == [
            'docker build -t registry.test/images/example/dev/web:latest -f frontend/web_Dockerfile frontend',
            'docker build -t registry.test/images/example/dev/api:latest -t registry.test/images/example/dev/api:v1 -f backend/api_Dockerfile backend',
            'docker push registry.test/images/example/dev/web:latest',
            'docker push registry.test/images/example/dev/api:latest',
            'docker push registry.test/images/example/dev/api:v1'
        ]
    }
}
println "PASS $scenario"
