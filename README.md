# Modular CI/CD Builder

A Jenkins Shared Library for building Docker images from one or more Git repositories.
A single Jenkins job can build a frontend and an API from different branches, then
deploy them together with Docker Compose. Each image gets its own build context.

The Jenkinsfile describes the sources, images and deployment module. The library
handles the steps they share, including checkout, image tagging and job parameters.

## How a run works

The [pipeline entry point](vars/ModularArtifactPipeline.groovy) reads the Jenkinsfile
and hands the job to [ArtifactExecutor](src/pipeline/artifact/util/ArtifactExecutor.groovy).
The build and deployment flows can run independently.

| Phase | Responsibility | Implementation |
| --- | --- | --- |
| Configure | Resolve the job mode, validate source names and register Jenkins parameters. | [Configuration](vars/GenerateModularConfig.groovy) |
| Checkout | Fetch each branch into a named workspace directory. | [SCMCheckOut](src/pipeline/stage/flow/SCMCheckOut.groovy) |
| Build | Prepare Dockerfiles, build all images, then push the requested tags. | [Docker flow](src/pipeline/flow/actions/Docker.groovy) |
| Deploy | Assemble Compose services and run the selected deployment stages. | [Docker Compose strategy](src/pipeline/module/strategy/DockerCompose.groovy) |

## Build two images from separate repositories

Register this repository as a trusted Jenkins Global Pipeline Library. The example uses
the library name `ModularCICD` and the branch `main`. Replace the example URLs,
credential IDs and registry with your own. The selected Jenkins agent needs Git, Docker
and permission to push images to the registry.

```groovy
@Library('ModularCICD@main') _

ModularArtifactPipeline {
    JOB_PURPOSE = 'Build'
    PROJECT_CODE = 'shop'
    BUILD_PLATFORM = 'docker'
    BUILD_NODE = 'docker_build'
    DO_BUILD = true
    REGISTRY_URL = 'registry.example.com'
    REPOSITORY_NAME = 'services'

    BUILD_SCM_CONFIG_LIST = [
        [name: 'frontend', branch: 'feature/web', url: 'https://git.example.com/shop/web.git', credentialsId: 'shop-read'],
        [name: 'backend', branch: 'main', url: 'https://git.example.com/shop/api.git', credentialsId: 'shop-read']
    ]
    BUILD_ARGUMENT_LIST = [
        [Image: 'web', Repository: 'frontend', Dockerfile: 'Dockerfile'],
        [Image: 'api', Repository: 'backend', Dockerfile: 'docker/Dockerfile']
    ]
}
```

The first run registers any missing job parameters and skips execution. Run the job
again after reviewing the parameters. A successful build **pushes** each image with
`latest` and any additional tags entered in Jenkins. For a job named `dev`, the first
image above is `registry.example.com/services/shop/dev/web:latest`.

| Image | Dockerfile source | Generated file | Build context |
| --- | --- | --- | --- |
| web | `frontend/Dockerfile` | `frontend/web_Dockerfile` | `frontend` |
| api | `backend/docker/Dockerfile` | `backend/api_Dockerfile` | `backend` |

## Selecting sources

- Each `BUILD_SCM_CONFIG_LIST` entry needs `name`, `branch` and `url`. Use a branch name
  such as `main` or `feature/web`. Only Git is supported. `scmType` defaults to `GIT`.
  Supply `credentialsId` for a private repository. Keep credentials out of URLs.
- **Checkout replaces the contents of each named directory** under the agent workspace.
  Names must be unique ignoring case and consist of letters, digits, underscores, dots
  or hyphens. Start with a letter, digit or underscore and avoid trailing dots.
- With one named repository, `Repository` is optional. With several, each build item
  must select one by its exact name. Multiple images can use the same repository.
  Image names must be unique ignoring case.
- Use a repository-relative `Dockerfile`, or select a template such as
  `DockerfileTemplate: 'next_js.StandaloneTemplate'` with `ConfigFile: 'build.env'`.
  Template settings are read from `deployment/config/<JOB_BASE_NAME>/build.env`
  inside the selected repository. The Next.js template requires `FROM_IMAGE` and `PROJECT_DIR`.
- Docker Compose reads its configuration, scripts and transfer files from the repository
  chosen by `MODULE_ARGUMENT.Repository`. The same single-repository default applies.
  The deployment node checks out the configured sources in its own workspace.

## Job configuration

| Setting | Behavior |
| --- | --- |
| `JOB_PURPOSE = 'Build'` | Run the build flow only. |
| `JOB_PURPOSE = 'Deploy'` | Run the deployment module only. |
| `JOB_PURPOSE = 'Dev'` (default) | Evaluate both flows in order. |
| `DO_BUILD` | Enable image builds. Defaults to `false`. |
| `OPEN_BUILD_UI` | Allow the Jenkins `DoBuild` parameter to override `DO_BUILD`. |
| `MODULE`, `MODULE_ARGUMENT` | Select a deployment strategy and supply its argument map. |
| `REGISTRY_URL`, `REPOSITORY_NAME` | Set in the Jenkinsfile or provide through the Jenkins environment. |

Configure SCM polling and cron schedules in Jenkins. The library reads the branch
from each repository entry and does not install a `GIT_REVISION` override.
`WebhookDev` is experimental and does not select branches from a webhook payload.

### Migrating existing jobs

The legacy `SCM = 'GIT'`, `GIT_URL` and optional `GIT_CREDENTIALS_ID` settings still use
Jenkins `BRANCH_NAME` and check out at the workspace root without deleting it. Remove
these settings when adopting `BUILD_SCM_CONFIG_LIST`. Omitting both forms skips checkout
and uses the current workspace. An explicitly empty list is rejected.

`BUILD_WORK_FLOW_ARGS_LIST` and `MODULE_ARG_MAP` are accepted as fallbacks for
`BUILD_ARGUMENT_LIST` and `MODULE_ARGUMENT` respectively. New keys take precedence.

Each registry setting is resolved independently, from left to right.

| Jenkinsfile setting | Jenkins environment | Legacy environment |
| --- | --- | --- |
| `REGISTRY_URL` | `REGISTRY_URL` | `GCP_REGISTRY_URL` |
| `REPOSITORY_NAME` | `REPOSITORY_NAME` | `DOCKER_ROUTER` |

## Local verification

Use Git and a JDK with a directory of Jenkins core and plugin jars. The test classpath
needs Groovy, Groovy CPS, Pipeline, Git, Structs, Generic Webhook Trigger, JSON-lib, SnakeYAML and
their dependencies. By default the runner looks in `../jenkins-lib`. To use another location, run

```sh
JENKINS_LIB_DIR=/path/to/jenkins-lib bash tests/run.sh
```

The [test runner](tests/run.sh) compiles the library with the Groovy CPS transformer
used by Jenkins. The [scenarios](tests/PipelineTest.groovy) exercise two local Git
repositories, legacy settings, first-run parameter setup, disabled builds, deployment
file selection and invalid configurations.

The tests use Git plugin classes to validate checkout options and a local Git client
to fetch real files. Jenkins steps are simulated. Docker commands are checked as
strings, so the tests never push images or deploy services.
