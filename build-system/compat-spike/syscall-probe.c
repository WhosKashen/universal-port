/* Tests which Linux syscalls this Android app sandbox kills (SIGSYS), blocks (ENOSYS/EPERM) or allows.
 * Each call runs in its own forked child with harmless arguments, so a kill is reported, not fatal. */
#define _GNU_SOURCE
#include <errno.h>
#include <stdio.h>
#include <sys/syscall.h>
#include <sys/wait.h>
#include <unistd.h>

struct probe { const char *name; long nr; };
#ifndef __NR_rseq
#define __NR_rseq 293
#endif
#ifndef __NR_clone3
#define __NR_clone3 435
#endif
#ifndef __NR_close_range
#define __NR_close_range 436
#endif
#ifndef __NR_openat2
#define __NR_openat2 437
#endif
#ifndef __NR_pidfd_open
#define __NR_pidfd_open 434
#endif
#ifndef __NR_faccessat2
#define __NR_faccessat2 439
#endif
#ifndef __NR_epoll_pwait2
#define __NR_epoll_pwait2 441
#endif
#ifndef __NR_io_uring_setup
#define __NR_io_uring_setup 425
#endif

static const struct probe probes[] = {
    {"rseq", __NR_rseq}, {"clone3", __NR_clone3}, {"faccessat2", __NR_faccessat2},
    {"openat2", __NR_openat2}, {"close_range", __NR_close_range}, {"pidfd_open", __NR_pidfd_open},
    {"epoll_pwait2", __NR_epoll_pwait2}, {"io_uring_setup", __NR_io_uring_setup},
    {"statx", __NR_statx}, {"getrandom", __NR_getrandom}, {"set_robust_list", __NR_set_robust_list},
    {"prlimit64", __NR_prlimit64}, {"futex", __NR_futex}, {"memfd_create", __NR_memfd_create},
    {"membarrier", __NR_membarrier}, {"userfaultfd", __NR_userfaultfd}, {"personality", __NR_personality},
    {"process_vm_readv", __NR_process_vm_readv}, {"mremap", __NR_mremap}, {"mprotect", __NR_mprotect},
    {"set_tid_address", __NR_set_tid_address}, {"ppoll", __NR_ppoll}, {"gettid", __NR_gettid},
};

int main(void) {
    for (unsigned i = 0; i < sizeof probes / sizeof probes[0]; i++) {
        printf("%-16s nr=%-4ld ", probes[i].name, probes[i].nr);
        fflush(stdout);
        pid_t p = fork();
        if (p == 0) {
            alarm(2); /* a call that blocks forever is reported as a timeout, not a hang */
            errno = 0;
            long r = syscall(probes[i].nr, 0L, 0L, 0L, 0L, 0L, 0L);
            printf("ret=%ld errno=%d\n", r, errno);
            fflush(stdout);
            _exit(0);
        }
        int st = 0;
        waitpid(p, &st, 0);
        if (WIFSIGNALED(st)) printf("KILLED by signal %d%s\n", WTERMSIG(st), WTERMSIG(st) == 31 ? " (SIGSYS: blocked by seccomp)" : WTERMSIG(st) == 14 ? " (SIGALRM: call blocked/waited)" : "");
    }
    return 0;
}
