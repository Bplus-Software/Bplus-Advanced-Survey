#include <stdio.h>
#include <stdlib.h>
char *dwgtext(const char *path); int dwgwrite(const char *path, const char *spec);
int main(int c, char **v) {
  const char *spec =
    "P\tPOINTS\t5\t0\t100.5\t200.25\t12.5\n"                 // ACI 5 (blue)
    "P\tPOINTS\t0\t16752384\t110\t210\t13\n"                 // true color 0xFF9F00
    "P\tSTAKE\t0\t0\t120\t205\t0\n"                          // Auto
    "L\tLINES\t2\t0\t0\t0\t30\t40\n"                         // ACI 2 (yellow)
    "W\tBOUNDARY\t30\t0\t1\t4\t0\t0\t10\t0\t10\t10\t0\t10\n" // closed, ACI 30
    "W3\tROAD3D\t0\t8963072\t0\t3\t0\t0\t10.25\t5\t5\t11.5\t10\t0\t12.75\n" // open true color 0x88CC00, varying Z
    "W3\tPAD\t1\t0\t1\t4\t20\t20\t45\t30\t20\t45\t30\t30\t45\t20\t30\t45\n" // ACI 1, uniform Z -> lwpolyline elevation
    "W3\tMIXED\t0\t0\t0\t2\t40\t40\tnan\t41\t41\t7.5\n"      // Auto, one vertex without Z
    "T\tNAMES\t4\t0\t100.7\t200.4\t0.5\tP1\n"               // ACI 4 (cyan) text
    "C\tDRAW\t2\t0\t50\t60\t7.5\n"                          // ACI 2 circle r=7.5
    "A\tDRAW\t0\t16711680\t50\t60\t7.5\t0\t90\n";         // true-color arc 0..90 deg
  int e = dwgwrite("/tmp/rt.dwg", spec); printf("write=%d\n", e);
  char *t = dwgtext("/tmp/rt.dwg"); printf("%s", t ? t : "(null)\n"); free(t); return 0; }
