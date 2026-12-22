#include <stdio.h>
#include <pthread.h>
#include <stdlib.h>
static void *worker(void *a) { (void)a; return (void *)42; }
int main(void) {
    void *p = malloc(1 << 20);               /* exercises malloc + getrandom */
    printf("glibc arm64 hello: malloc %s\n", p ? "ok" : "failed");
    fflush(stdout);
    pthread_t t; void *r = 0;
    if (pthread_create(&t, 0, worker, 0) == 0 && pthread_join(t, &r) == 0)
        printf("glibc arm64 thread: ok result=%ld\n", (long)r);
    else
        printf("glibc arm64 thread: failed\n");
    return 0;
}
