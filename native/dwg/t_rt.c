#include <stdio.h>
#include <stdlib.h>
char *dwgtext(const char *path); int dwgwrite(const char *path, const char *spec);
int main(int c, char **v) {
  const char *spec = "P\tPOINTS\t100.5\t200.25\t12.5\nP\tPOINTS\t110\t210\t13\nP\tSTAKE\t120\t205\t0\nL\tLINES\t0\t0\t30\t40\nW\tBOUNDARY\t1\t4\t0\t0\t10\t0\t10\t10\t0\t10\n"
    "W3\tROAD3D\t0\t3\t0\t0\t10.25\t5\t5\t11.5\t10\t0\t12.75\n"   // varying Z -> 3D polyline
    "W3\tPAD\t1\t4\t20\t20\t45\t30\t20\t45\t30\t30\t45\t20\t30\t45\n"           // uniform Z -> lwpolyline elevation
    "W3\tMIXED\t0\t2\t40\t40\tnan\t41\t41\t7.5\n"                                    // one vertex without Z -> nan to 0 in 3D polyline
    "T\tNAMES\t100.7\t200.4\t0.5\tP1\n";
  int e = dwgwrite("/tmp/rt.dwg", spec); printf("write=%d\n", e);
  char *t = dwgtext("/tmp/rt.dwg"); printf("%s", t ? t : "(null)\n"); free(t); return 0; }
