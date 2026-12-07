/* B+ Advanced Survey - GPLv3-or-later. Writes a NEW DWG (R2000 / AC1015) with LibreDWG from a text spec.
   Spec lines (tab separated, same shapes dwgtext prints):
     P layer x y z            point
     L layer x1 y1 x2 y2      line
     W layer closed n x y ... lwpolyline
     T layer x y h text       text (left aligned)
   Returns 0 on success, else a nonzero error code. Metric (imperial=0). */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "dwg.h"
#include "dwg_api.h"

static void clean(char *s) { for (; *s; s++) if (strchr("<>/\\\":;?*|=`,", *s) || (unsigned char)*s < 32) *s = '_'; }

static void setlayer(Dwg_Data *dwg, Dwg_Object *eo, const char *name) {
  char nm[256]; strncpy(nm, name, 255); nm[255] = 0; clean(nm);
  if (!nm[0] || !strcmp(nm, "0")) return;
  BITCODE_H h = dwg_find_tablehandle(dwg, nm, "LAYER");
  if (!h) { dwg_add_LAYER(dwg, nm); h = dwg_find_tablehandle(dwg, nm, "LAYER"); }
  if (h && eo && eo->tio.entity) eo->tio.entity->layer = dwg_add_handleref(dwg, 5, h->absolute_ref, NULL);
}

int dwgwrite(const char *path, const char *spec) {
  Dwg_Data *dwg = dwg_new_Document(R_2000, 0, 0);
  if (!dwg) return 1;
  Dwg_Object *ms = dwg_model_space_object(dwg);
  if (!ms || !ms->tio.object) { dwg_free(dwg); free(dwg); return 2; }
  Dwg_Object_BLOCK_HEADER *hdr = ms->tio.object->tio.BLOCK_HEADER;
  char *copy = strdup(spec), *save = NULL;
  if (!copy) { dwg_free(dwg); free(dwg); return 3; }
  for (char *ln = strtok_r(copy, "\n", &save); ln; ln = strtok_r(NULL, "\n", &save)) {
    char *tk[600]; int n = 0; char *s2 = NULL;
    for (char *t = strtok_r(ln, "\t", &s2); t && n < 600; t = strtok_r(NULL, "\t", &s2)) tk[n++] = t;
    if (n < 2) continue;
    BITCODE_BL before = dwg->num_objects;
    if (tk[0][0] == 'P' && n >= 5) {
      dwg_point_3d p = { atof(tk[2]), atof(tk[3]), atof(tk[4]) };
      if (!dwg_add_POINT(hdr, &p)) continue;
    } else if (tk[0][0] == 'L' && n >= 6) {
      dwg_point_3d a = { atof(tk[2]), atof(tk[3]), 0 }, b = { atof(tk[4]), atof(tk[5]), 0 };
      if (!dwg_add_LINE(hdr, &a, &b)) continue;
    } else if (tk[0][0] == 'W' && n >= 4) {
      int k = atoi(tk[3]); if (k < 2 || n < 4 + 2 * k) continue;
      dwg_point_2d *pts = malloc(sizeof(dwg_point_2d) * k); if (!pts) continue;
      for (int i = 0; i < k; i++) { pts[i].x = atof(tk[4 + 2 * i]); pts[i].y = atof(tk[5 + 2 * i]); }
      Dwg_Entity_LWPOLYLINE *w = dwg_add_LWPOLYLINE(hdr, k, pts); free(pts);
      if (!w) continue;
      if (atoi(tk[2])) w->flag |= 512;
    } else if (tk[0][0] == 'T' && n >= 6) {
      dwg_point_3d p = { atof(tk[2]), atof(tk[3]), 0 };
      if (!dwg_add_TEXT(hdr, tk[5], &p, atof(tk[4]))) continue;
    } else continue;
    /* the entity just added is the last entity object; find it */
    for (BITCODE_BL i = dwg->num_objects; i > before; i--) {
      Dwg_Object *o = &dwg->object[i - 1];
      if (o->supertype == DWG_SUPERTYPE_ENTITY && o->fixedtype != DWG_TYPE_SEQEND) { setlayer(dwg, o, tk[1]); break; }
    }
  }
  free(copy);
  int err = dwg_write_file(path, dwg);
  dwg_free(dwg); free(dwg);
  return err >= DWG_ERR_CRITICAL ? err : 0;
}
