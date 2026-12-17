# JEPA/Qwen resource admission experiment

17 December 2026: local Java 21.0.12.1 compiler, --release 17. Test output:
PASS: exclusive admission, stale token, double close, exception cleanup, 100 concurrent rounds

Reproduce:
    cd tools/jepa-admission
    javac --release 17 -d classes AiResourceLease.java AiResourceLeaseTest.java
    java -cp classes fr.studioniko.automation.AiResourceLeaseTest

This is a process-local admission primitive, not an integrated engine coordinator. A single shared instance must be owned by the application coordinator. All paths into native Qwen and JEPA must acquire before allocating and release after actual native cleanup, including exceptions and cancellation. Never release on a cancellation request alone. Apply existing ResourceGuard before entry and after resource changes. If JEPA is hosted in a separate process, a central broker must hold the lease across IPC until worker completion or confirmed process death. This Java primitive alone does not enforce cross-process exclusivity. The test simulates calls; it does not run models concurrently.

Previous JNI CI: https://github.com/Nikoju1977/Nikoautomation/actions/runs/49960598694 (success). No production source changed, no APK, no release, no new CI requested by this commit. Physical device and app integration remain unqualified.
