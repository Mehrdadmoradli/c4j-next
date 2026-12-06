package fixture;

import io.github.Mehrdadmoradli.c4jnext.runtime.InheritanceApp;
import io.github.Mehrdadmoradli.c4jnext.runtime.InvocationIsolationApp;
import io.github.Mehrdadmoradli.c4jnext.runtime.OldExpressionsApp;

import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Run the full MVP behavior check with {@code mvn "-Dit.test=MvpBehaviorSuite" verify}.
 * Each fixture runs in its own JVM with the packaged agent and assertions enabled.
 */
class MvpBehaviorSuite {
    @TempDir Path temp;

    @Test
    void packagedAgentDiscoversContractsAndPreservesUncheckedResults() throws Exception {
        try (var jar = new JarFile(Path.of(System.getProperty("agentJar")).toFile())) {
            assertEquals("io.github.Mehrdadmoradli.c4jnext.agent.C4JNextAgent",
                    jar.getManifest().getMainAttributes().getValue("Premain-Class"));
        }

        String fixture = DiscoveryApp.class.getName();
        var baseline = DiscoveryIT.launchFixture(temp, fixture, false);
        var instrumented = DiscoveryIT.launchFixture(temp, fixture, true);
        assertEquals(List.of("5/5", "3/3", "checks=0"), baseline.stdout());
        assertEquals(List.of("5/5", "3/3", "checks=2"), instrumented.stdout());
        assertNoTransformationErrors(instrumented);
    }

    @Test
    void enforcesPreconditionsAndPostconditionsWithResultsAndTargetInjection() throws Exception {
        verifyFixture(MethodContractsApp.class, "method contracts passed");
    }

    @Test
    void checksMethodAndConstructorInvariants() throws Exception {
        verifyFixture(InvariantApp.class, "invariants passed");
    }

    @Test
    void isolatesNestedRecursiveAndConcurrentCallsAndPreservesApplicationExceptions() throws Exception {
        verifyFixture(InvocationIsolationApp.class, "invocation isolation passed");
    }

    @Test
    void capturesOldValuesByExpressionAndInvocation() throws Exception {
        verifyFixture(OldExpressionsApp.class, "old expressions passed");
    }

    @Test
    void resolvesSuperclassAndInterfaceContractsAtTheirMethodBoundaries() throws Exception {
        verifyFixture(InheritanceApp.class, "contract inheritance passed");
    }

    @Test
    void composesInheritedChecksAndReportsLspViolations() throws Exception {
        verifyFixture(CompositionApp.class, "contract composition passed");
    }

    private void verifyFixture(Class<?> fixture, String successMessage) throws Exception {
        var output = DiscoveryIT.launchFixture(temp, fixture.getName(), true);
        assertEquals(List.of(successMessage), output.stdout());
        assertNoTransformationErrors(output);
    }

    private static void assertNoTransformationErrors(DiscoveryIT.Output output) {
        assertTrue(output.stderr().stream().noneMatch(line -> line.startsWith("C4J Next could not transform")),
                output.stderr().toString());
    }
}
