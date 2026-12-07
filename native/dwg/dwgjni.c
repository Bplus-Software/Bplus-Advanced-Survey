/* Survey Navigator - GPLv3-or-later. JNI entry for reading and writing DWG via LibreDWG. */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
char *dwgtext(const char *path);
JNIEXPORT jbyteArray JNICALL Java_com_bplus_surveynavigator_DwgNative_read(JNIEnv *env, jclass cls, jstring jpath) {
  const char *path = (*env)->GetStringUTFChars(env, jpath, NULL);
  if (!path) return NULL;
  char *s = dwgtext(path);
  (*env)->ReleaseStringUTFChars(env, jpath, path);
  if (!s) return NULL;
  jsize n = (jsize)strlen(s);
  jbyteArray out = (*env)->NewByteArray(env, n);
  if (out) (*env)->SetByteArrayRegion(env, out, 0, n, (const jbyte *)s);
  free(s);
  return out;
}

int dwgwrite(const char *path, const char *spec);
JNIEXPORT jint JNICALL Java_com_bplus_surveynavigator_DwgNative_write(JNIEnv *env, jclass cls, jstring jpath, jbyteArray jspec) {
  const char *path = (*env)->GetStringUTFChars(env, jpath, NULL);
  if (!path) return -1;
  jsize n = (*env)->GetArrayLength(env, jspec);
  char *spec = (char *)malloc((size_t)n + 1);
  if (!spec) { (*env)->ReleaseStringUTFChars(env, jpath, path); return -2; }
  (*env)->GetByteArrayRegion(env, jspec, 0, n, (jbyte *)spec); spec[n] = 0;
  int r = dwgwrite(path, spec);
  free(spec); (*env)->ReleaseStringUTFChars(env, jpath, path);
  return r;
}
