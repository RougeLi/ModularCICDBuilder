import com.cloudbees.groovy.cps.Continuable
import com.cloudbees.groovy.cps.CpsTransformer
import com.cloudbees.groovy.cps.Outcome
import org.codehaus.groovy.control.CompilationUnit
import org.codehaus.groovy.control.CompilerConfiguration

// Compile the library and the Jenkins step doubles with the same CPS transformation.
def fixtures = new File(args[0])
def compiler = new CompilerConfiguration()
compiler.addCompilationCustomizers(new CpsTransformer())
compiler.targetDirectory = new File(fixtures, 'classes')
def unit = new CompilationUnit(compiler)
for (path in ['src', 'vars']) {
    new File(path).eachFileRecurse(groovy.io.FileType.FILES) { source ->
        if (source.name.endsWith('.groovy')) {
            unit.addSource(source)
        }
    }
}
unit.compile()

// A fresh class loader per job keeps static library state isolated.
def scenarios = ['multi', 'legacy', 'registry-precedence', 'first-run', 'disabled', 'deploy', 'invalid', 'invalid-deploy']
for (scenario in scenarios) {
    def loader = new GroovyClassLoader(this.class.classLoader)
    loader.addClasspath(compiler.targetDirectory.path)
    def binding = new Binding([args: [fixtures.path, scenario]])
    def shell = new GroovyShell(loader, binding, compiler)
    def runner = new Continuable(shell.parse(new File('tests/PipelineTest.groovy')))
    def result = use(Continuable.categories) { runner.run0(new Outcome(null, null)) }
    if (result.abnormal) {
        throw result.abnormal
    }
    assert !runner.isResumable()
    loader.close()
}
