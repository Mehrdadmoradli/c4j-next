# Phase 7 thesis checkpoint

The checkpoint `phase-7-thesis-freeze` covers the mandatory and high-priority Java 25 prototype on 2026-11-23. The Git base is `1c9ba4a6b7da564d8d9e14137ca87835205993d4`. The tested Phase 7 changes are in the working tree, so this base identifies the parent of the evaluated changes. The SHA-256 fingerprint for the exact 37 build inputs is `460338ec7fc5daad0121fe8e44d73dc67bc66503a27de6975ce709e4d5385d38`. Record the Phase 7 commit ID after the reviewed changes are committed.

## Reproduce the prototype

The verification used Windows 11, Eclipse Temurin 25.0.5+8, Maven 3.10.0, Byte Buddy 1.18.15, ASM 9.10.1, ASM Commons and ASM Tree 9.7, and JUnit Jupiter 5.11.4. The source and test release is Java 25. From a clean checkout root:

```powershell
mvn clean verify
if ($LASTEXITCODE) { exit $LASTEXITCODE }
mvn clean verify
if ($LASTEXITCODE) { exit $LASTEXITCODE }
```

Both runs passed all seven Failsafe integration tests. Verification used an isolated copy of the project root with the existing Maven cache and `-o`. Each agent fixture runs in a fresh JVM with `-ea` and `-javaagent:target/c4j-next-0.1.0-SNAPSHOT.jar`. The fixture classpath contains the test classes and shaded JAR. `DiscoveryIT` also runs a control without the agent and uses `=debug` for discovery output. The remaining tests use the default configuration. Named tests and their supported scope are in the [feature matrix](feature-support.md).

The fingerprint hashes the files under `src` and `pom.xml` as read for the build. It hashes the UTF-8 text of sorted `relative/path sha256` rows separated by LF, without a trailing newline. Individual hashes use the raw file bytes, so keep checkout line endings the same when comparing fingerprints.

```powershell
$root = (Get-Location).Path
$files = @(Get-Item pom.xml) + @(Get-ChildItem src -Recurse -File)
$rows = foreach ($file in $files | Sort-Object FullName) {
    $path = $file.FullName.Substring($root.Length + 1).Replace('\', '/')
    "$path $((Get-FileHash -Algorithm SHA256 -LiteralPath $file.FullName).Hash.ToLowerInvariant())"
}
$sha = [Security.Cryptography.SHA256]::Create()
try {
    -join ($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($rows -join "`n")) |
        ForEach-Object { $_.ToString('x2') })
} finally {
    $sha.Dispose()
}
```

## Composition evidence

The [comparison script](agents/research/compare-composition.ps1) builds the pinned [C4J source](reference-sources.md), then runs [CompositionApp](../src/test/java/fixture/CompositionApp.java) against both agents. The fixtures differ only in their API imports. Both are compiled with `javac --release 8` and run on Java 25 with `-ea`, `-javaagent`, and `--skip-entry-dependencies` as a fixture argument. The reference run also opens `java.base/java.lang` to unnamed modules.

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File docs/agents/research/compare-composition.ps1 `
    -ReferenceRoot 'C:\refs\C4J' -LegacyLib 'C:\refs\C4J-libs'
```

The reference uses Javassist 3.33.0-GA and Log4j 1.2.16 on its agent boot classpath. The supplied `c4j-6.0.0-for-java-8.jar` contributes just the generated JAXB configuration classes. Its SHA-256 is `60245e6dd7136425f4304cc79638ebf2e69ebd5b0ab6520c209fa77953cfa2a7`. The legacy library directory must also contain `jakarta.xml.bind-api-2.3.3.jar`. The script uses JAXB Runtime and TXW2 2.3.6, iStack Commons Runtime 3.0.12, and Jakarta Activation 1.2.2 from the Maven cache. Use `-MavenCache` or `-NextJar` to point to a different cache or shaded JAR.

| Fixture | Compared behavior |
|---|---|
| Vertical superclass and subclass | The ancestor declares the signature, so C4J suppresses the descendant's explicit precondition. Both postconditions still run in order. A rejected ancestor precondition blocks the body. |
| Horizontal two-interface implementation | Independent preconditions run in discovery order. All pass enters the body, all fail reports the last failure, and mixed outcomes report an LSP violation. |
| Mixed superclass and two interfaces | The first disagreement blocks the body and remaining preconditions. On normal return, postconditions and invariants run in discovery order and each stops at its first violation. |

The packaged-agent test also covers a supported `old()` entry dependency participating in the precondition result. C4J's `PreAndPostConditionTransformer.getPreConditions()` includes methods with such dependencies. Executable parity for this case is unavailable on the verification setup because the legacy rewrite produces a `VerifyError` for a missing stack map frame. Run the comparison with `-IncludeEntryDependencies` to reproduce that limitation.

## Constructor invariant timing

A follow-up comparison on 2026-12-06 traced one successful construction of a subclass `B` extending `A`. Both classes had a directly associated contract with one invariant. The fixture called `new B()`. The constructor `B()` delegated to `B(int)` through `this(1)`, and `B(int)` called `super()`. Each invariant printed a distinct marker so its evaluation could be located relative to the constructor bodies.

| Constructor body just completed | C4J 6.0.0 invariant evaluations | Phase 7 C4J Next | Revised C4J Next |
|---|---|---|---|
| `A()`, reached through `super()` | A | None | A |
| `B(int)`, reached through `this(1)` | A, then B | None | A, then B |
| `B()`, the outermost constructor | A, then B | A, then B | A, then B |
| **Total for one application object** | **A three times, B twice** | **A once, B once** | **A three times, B twice** |

The timing changes what an invariant can observe. C4J checked the superclass state before the subclass constructor resumed. It also checked the subclass state before the outer `B()` body ran. The Phase 7 prototype waited until the complete object had been initialized. A field assigned in the outer constructor can therefore satisfy an invariant at the prototype’s check point even if it would fail an earlier C4J check. Conversely, an intermediate violation that the outer constructor repairs can escape detection in the Phase 7 prototype. These consequences follow from the observed timing. The fixture itself completed successfully with both agents.

After the implementation change, the same probe produced the C4J sequence at all three exits. The revised agent selects invariants using the class declaring the returning constructor. An exceptional exit skips its own check. Earlier successful exits in the same chain have already checked their invariants.

The comparison used Java 25 with assertions enabled, the supplied `c4j-6.0.0-for-java-8.jar` with Javassist 3.33.0-GA, and the packaged C4J Next agent. The two fixture versions used the same constructor bodies and invariant markers, with the imports adapted to each API. The table counts invariant markers for the application construction. The C4J Next trace also printed constructor-body messages when it created contract instances. The existing prototype fixture separately exercises constructor delegation, superclass construction, and exceptional exits. [InvariantApp.java](../src/tests/java/fixture/InvariantApp.java)

### Compatibility limitation during construction

The revised prototype reproduced the C4J 6.0.0 invariant order at all three successful constructor exits in the probe above. Two differences remain relevant when a constructor calls an instrumented method on the object being initialized.

1. **When the method body executes.** In the C4J getter probe, the constructor called a public getter before setting the field required by its invariant. The getter body executed and C4J reported the violation at getter exit. C4J Next evaluates method invariants at entry as well. If the entry check fails, the getter body never executes. Any side effects in that body can therefore differ between the two agents.
2. **What happens when construction fails.** In the same C4J probe, the getter violation caused the constructor to exit exceptionally. C4J evaluated the invariant a second time as the constructor unwound. C4J Next checks constructor invariants only on normal return, so the failure propagates without that second evaluation. The reference observation covers this specific failure path. The behavior of C4J for other causes of constructor failure remains unverified here.

## Architecture and limits

Method advice drives a thread-local stack of invocation frames. An immutable plan carries ordered checks at each boundary and holds the association metadata outside the invocation. Entry snapshots retain object identity. The frozen build checked invariants after successful outermost construction. The revised agent uses Byte Buddy exit advice on successful constructor returns. Calls to instrumented methods during construction use ordinary method checks. ASM handles `old()` call sites.

The comparison covers C4J's default precondition policy with violations thrown. C4J Next also evaluates ordinary invariants at method entry as required by Phase 3. The reference runs ordinary invariant bodies at exit. C4J Next uses contract instances per invocation and pairs synthetic delegates with separate superclass boundaries. Preconditions across a generated delegate and the superclass body are evaluated in their respective frames. Exact composition across those frames has no parity claim. The same applies to deeper mixtures of interface and superclass failures and to explicit `super` calls that enter another instrumented method. Basic diamond discovery is covered by `InheritanceIT`.

A default-only interface body and a newly applicable check on an inherited final method have no added method boundary. Contracts on exceptional exits, constructor and invariant `old()`, purity, static checks, external association, configurable C4J violation actions, and arbitrary expression capture remain outside the evaluated subset. See the [feature matrix](feature-support.md) for narrower supported cases and test evidence.

## Implementation effort

| Phase | Planned development days | Recorded elapsed session effort |
|---|---:|---|
| Agent and public API | 1 | Build evidence recorded |
| Method contracts | 1 | About five minutes |
| Invariants and construction | 1 | About ten minutes |
| Invocation isolation | 1 | A few minutes |
| Old expressions | 2 | Several minutes |
| Inheritance discovery | 1 | Several minutes |
| Composition and checkpoint | 1 | Several minutes |

The elapsed notes describe implementation sessions. They cover a different measure from the planned development days. The detailed work and verification for each phase are in the [implementation plan](agents/plans/2026-11-21-c4j-next-mvp.md).
