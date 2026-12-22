/* Exec spike: a harmless arm64 program. If the app can run this from its private
 * storage on the phone, delivering other executables as components is feasible. */
#include <stdio.h>
#include <unistd.h>

int main(void) {
#if defined(__aarch64__)
    const char *arch = "aarch64";
#else
    const char *arch = "other";
#endif
    printf("exec-spike ok arch=%s pid=%d uid=%d\n", arch, (int)getpid(), (int)getuid());
    return 0;
}
