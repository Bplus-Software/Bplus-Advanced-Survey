/* Survey Navigator - GPLv3-or-later. JNI entry for reading and writing DWG via LibreDWG. */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "dwg.h"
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

int dwgwrite_v(const char *path, const char *spec, int ver);
extern int dwgw_pdmode, dwgw_dxf;
extern double dwgw_pdsize;

static jint write_common(JNIEnv *env, jstring jpath, jbyteArray jspec, jint ver, jint pdmode, jdouble pdsize, jint dxf) {
  const char *path = (*env)->GetStringUTFChars(env, jpath, NULL);
  if (!path) return -1;
  jsize n = (*env)->GetArrayLength(env, jspec);
  char *spec = (char *)malloc((size_t)n + 1);
  if (!spec) { (*env)->ReleaseStringUTFChars(env, jpath, path); return -2; }
  (*env)->GetByteArrayRegion(env, jspec, 0, n, (jbyte *)spec); spec[n] = 0;
  dwgw_pdmode = pdmode; dwgw_pdsize = pdsize; dwgw_dxf = dxf;
  int v = ver == 1 ? R_2010 : ver == 2 ? R_2018 : R_2000;   /* 0 AutoCAD 2000, 1 = 2010, 2 = 2018 */
  int r = dwgwrite_v(path, spec, v);
  dwgw_pdmode = -1; dwgw_pdsize = 0; dwgw_dxf = 0;
  free(spec); (*env)->ReleaseStringUTFChars(env, jpath, path);
  return r;
}

JNIEXPORT jint JNICALL Java_com_bplus_surveynavigator_DwgNative_write(JNIEnv *env, jclass cls, jstring jpath, jbyteArray jspec, jint ver, jint pdmode, jdouble pdsize) {
  return write_common(env, jpath, jspec, ver, pdmode, pdsize, 0);
}

JNIEXPORT jint JNICALL Java_com_bplus_surveynavigator_DwgNative_writeDxf(JNIEnv *env, jclass cls, jstring jpath, jbyteArray jspec, jint ver, jint pdmode, jdouble pdsize) {
  return write_common(env, jpath, jspec, ver, pdmode, pdsize, 1);
}
