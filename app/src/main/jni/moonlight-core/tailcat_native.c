#include <dlfcn.h>
#include <jni.h>
#include <pthread.h>
#include <stdint.h>
#include <stddef.h>

/* libtailcat ABI v1. Keep the library loaded for the lifetime of the process. */
static pthread_once_t load_once = PTHREAD_ONCE_INIT;
static uint32_t (*abi_version)(void);
static int32_t (*client_new)(char *, uint64_t *, char **);
static int32_t (*client_dial)(uint64_t, uint64_t, uint16_t, int32_t, uint64_t *, char **);
static int32_t (*client_disco_ping)(uint64_t, uint64_t, char **, char **);
static int32_t (*address_parse)(char *, char **, char **);
static int (*set_android_network)(char *);
static int32_t (*token_new)(int64_t, uint64_t *, char **);
static int32_t (*conn_read)(uint64_t, uint64_t, void *, size_t, size_t *, char **);
static int32_t (*conn_write)(uint64_t, uint64_t, void *, size_t, size_t *, char **);
static int32_t (*close_write)(uint64_t, uint64_t, char **);
static int32_t (*key_generate)(char **, char **);
static void (*tc_free)(void *);
static int32_t (*close_handle)(uint64_t, char **);
static int ready;

static void load_tailcat(void) {
    void *library = dlopen("libtailcat.so", RTLD_NOW | RTLD_LOCAL);
    if (!library) {
        return;
    }
    abi_version = dlsym(library, "tc_abi_version");
    client_new = dlsym(library, "tc_client_new");
    client_dial = dlsym(library, "tc_client_dial");
    client_disco_ping = dlsym(library, "tc_client_disco_ping");
    address_parse = dlsym(library, "tc_address_parse");
    set_android_network = dlsym(library, "tc_set_android_network");
    token_new = dlsym(library, "tc_token_new");
    conn_read = dlsym(library, "tc_conn_read");
    conn_write = dlsym(library, "tc_conn_write");
    close_write = dlsym(library, "tc_conn_close_write");
    key_generate = dlsym(library, "tc_key_generate");
    tc_free = dlsym(library, "tc_free");
    close_handle = dlsym(library, "tc_close");
    ready = abi_version && abi_version() == 1 && client_new && client_dial && token_new &&
            conn_read && conn_write && close_write && key_generate && tc_free && close_handle;
}

JNIEXPORT jboolean JNICALL Java_com_limelight_nvstream_jni_TailcatNative_isAvailable(
        JNIEnv *env, jclass clazz) {
    pthread_once(&load_once, load_tailcat);
    return ready ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL Java_com_limelight_nvstream_jni_TailcatNative_openClient(
        JNIEnv *env, jclass clazz, jstring config) {
    pthread_once(&load_once, load_tailcat);
    if (!ready || !config) {
        return -1;
    }
    const char *json = (*env)->GetStringUTFChars(env, config, NULL);
    if (!json) {
        return -5;
    }
    uint64_t handle = 0;
    int32_t status = client_new((char *) json, &handle, NULL);
    (*env)->ReleaseStringUTFChars(env, config, json);
    return status == 0 ? (jlong) handle : -status;
}

JNIEXPORT jlong JNICALL Java_com_limelight_nvstream_jni_TailcatNative_dial(
        JNIEnv *env, jclass clazz, jlong client, jint port, jint protocol, jlong timeout_ns) {
    pthread_once(&load_once, load_tailcat);
    if (!ready || port < 1 || port > UINT16_MAX || (protocol != 1 && protocol != 2)) {
        return -1;
    }
    uint64_t token = 0;
    int32_t status = token_new(timeout_ns, &token, NULL);
    if (status != 0) {
        return -status;
    }
    uint64_t handle = 0;
    status = client_dial(client, token, (uint16_t) port, protocol, &handle, NULL);
    close_handle(token, NULL);
    return status == 0 ? (jlong) handle : -status;
}

/**
 * @brief Run a bounded path discovery probe on the existing Tailcat client.
 */
JNIEXPORT jstring JNICALL Java_com_limelight_nvstream_jni_TailcatNative_discoPing(
        JNIEnv *env, jclass clazz, jlong client, jlong timeout_ns) {
    pthread_once(&load_once, load_tailcat);
    if (!ready || !client_disco_ping || client <= 0 || timeout_ns <= 0) {
        return NULL;
    }
    uint64_t token = 0;
    if (token_new(timeout_ns, &token, NULL) != 0) {
        return NULL;
    }
    char *json = NULL;
    int32_t status = client_disco_ping(client, token, &json, NULL);
    close_handle(token, NULL);
    jstring result = status == 0 && json ? (*env)->NewStringUTF(env, json) : NULL;
    tc_free(json);
    return result;
}

/**
 * @brief Read relay metadata without returning the Tailcat invite or its pre-shared key.
 */
JNIEXPORT jstring JNICALL Java_com_limelight_nvstream_jni_TailcatNative_describeAddress(
        JNIEnv *env, jclass clazz, jstring address) {
    pthread_once(&load_once, load_tailcat);
    if (!ready || !address_parse || !address) {
        return NULL;
    }
    const char *text = (*env)->GetStringUTFChars(env, address, NULL);
    if (!text) {
        return NULL;
    }
    char *json = NULL;
    int32_t status = address_parse((char *) text, &json, NULL);
    (*env)->ReleaseStringUTFChars(env, address, text);
    jstring result = status == 0 && json ? (*env)->NewStringUTF(env, json) : NULL;
    tc_free(json);
    return result;
}

/**
 * @brief Supply Android's default link properties to the native interface getter.
 */
JNIEXPORT jboolean JNICALL Java_com_limelight_nvstream_jni_TailcatNative_updateAndroidNetwork(
        JNIEnv *env, jclass clazz, jstring snapshot) {
    pthread_once(&load_once, load_tailcat);
    if (!ready || !set_android_network || !snapshot) {
        return JNI_FALSE;
    }
    const char *json = (*env)->GetStringUTFChars(env, snapshot, NULL);
    if (!json) {
        return JNI_FALSE;
    }
    int status = set_android_network((char *) json);
    (*env)->ReleaseStringUTFChars(env, snapshot, json);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

/* Pack status and byte count separately so an I/O failure never hides bytes transferred. */
JNIEXPORT jlong JNICALL Java_com_limelight_nvstream_jni_TailcatNative_transferDirect(
        JNIEnv *env, jclass clazz, jlong connection, jobject buffer, jint offset, jint length,
        jboolean write, jlong timeout_ns) {
    pthread_once(&load_once, load_tailcat);
    if (!ready || !buffer || offset < 0 || length < 0) {
        return (jlong) 1 << 32;
    }
    jlong capacity = (*env)->GetDirectBufferCapacity(env, buffer);
    void *bytes = (*env)->GetDirectBufferAddress(env, buffer);
    if (!bytes || capacity < (jlong) offset + length) {
        return (jlong) 1 << 32;
    }
    uint64_t token = 0;
    int32_t status = timeout_ns == -1 ? 0 : token_new(timeout_ns, &token, NULL);
    size_t transferred = 0;
    if (status == 0) {
        void *range = (unsigned char *) bytes + offset;
        status = write ? conn_write(connection, token, range, length, &transferred, NULL) :
                         conn_read(connection, token, range, length, &transferred, NULL);
        if (token != 0) {
            close_handle(token, NULL);
        }
    }
    return ((jlong) status << 32) | (uint32_t) transferred;
}

JNIEXPORT jint JNICALL Java_com_limelight_nvstream_jni_TailcatNative_close(
        JNIEnv *env, jclass clazz, jlong handle) {
    pthread_once(&load_once, load_tailcat);
    return ready ? close_handle(handle, NULL) : 2;
}

JNIEXPORT jint JNICALL Java_com_limelight_nvstream_jni_TailcatNative_closeWrite(
        JNIEnv *env, jclass clazz, jlong handle) {
    pthread_once(&load_once, load_tailcat);
    return ready ? close_write(handle, 0, NULL) : 2;
}

JNIEXPORT jstring JNICALL Java_com_limelight_nvstream_jni_TailcatNative_generateIdentity(
        JNIEnv *env, jclass clazz) {
    pthread_once(&load_once, load_tailcat);
    if (!ready) {
        return NULL;
    }
    char *json = NULL;
    if (key_generate(&json, NULL) != 0) {
        return NULL;
    }
    jstring result = (*env)->NewStringUTF(env, json);
    tc_free(json);
    return result;
}
