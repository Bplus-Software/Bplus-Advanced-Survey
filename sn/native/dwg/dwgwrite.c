/* B+ Advanced Survey - GPLv3-or-later. Writes a NEW DWG (R2000 / AC1015) with LibreDWG from a text spec.
   Spec lines (tab separated, same shapes dwgtext prints). Every record carries aci and rgb (0xRRGGBB; both 0 =
   automatic: closed shapes red (ACI 1), open green (ACI 3), texts ByLayer) right after the layer:
     P layer aci rgb x y z            point (aci/rgb unused)
     L layer aci rgb x1 y1 x2 y2      line
     W layer aci rgb closed n x y ... lwpolyline (2D)
     W3 layer aci rgb closed n x y z ... polyline with elevations; z "nan" = vertex without one.
       All-equal z becomes an LWPOLYLINE with elevation (stays readable everywhere); varying z a 3D POLYLINE.
     T layer aci rgb x y h text       text (left aligned)
   True color (rgb) is written only for R2004 and newer; R2000 keeps the ACI (nearest) only.
   Returns 0 on success, else a nonzero error code. Metric (imperial=0). */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "dwg.h"
#include "dwg_api.h"
#include <math.h>

int dwgw_ascii_layers = 1;   /* layer names: ASCII only (non-ASCII would be written as \U+ escapes, which strict readers reject) */
int dwgw_pdmode = -1;      /* AutoCAD point style (PDMODE); -1 leaves the default */
double dwgw_pdsize = 0;    /* point size in drawing units (PDSIZE) */
int dwgw_dxf = 0;          /* 1: write a versioned DXF instead of DWG */
static void clean(char *s) { for (; *s; s++) if (strchr("<>/\\\":;?*|=`,", *s) || (unsigned char)*s < 32) *s = '_'; }

static void setlayer(Dwg_Data *dwg, Dwg_Object *eo, const char *name) {
  char nm[256]; strncpy(nm, name, 255); nm[255] = 0; clean(nm);
  if (dwgw_ascii_layers) {
    int bad = 0, ok = 0;
    for (char *p = nm; *p; p++) { unsigned char ch = (unsigned char)*p; if (ch >= 128) { *p = '_'; bad = 1; } else if (ch != '_' && ch != '$' && ch != '-' && ch != ' ' && !((ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z'))) *p = '_'; }
    for (char *p = nm; *p; p++) if (*p != '_') ok = 1;
    if (bad && !ok) { /* only non-ASCII: same input name must give the same layer */
      unsigned h = 5381; for (const char *p = name; *p; p++) h = h * 33 + (unsigned char)*p;
      snprintf(nm, sizeof nm, "LAYER_%05u", h % 100000u);
    }
    if (strlen(nm) > 31) nm[31] = 0;
  }
  if (!nm[0] || !strcmp(nm, "0")) return;
  BITCODE_H h = dwg_find_tablehandle(dwg, nm, "LAYER");
  if (!h) { dwg_add_LAYER(dwg, nm); h = dwg_find_tablehandle(dwg, nm, "LAYER"); }
  if (h && eo && eo->tio.entity) eo->tio.entity->layer = dwg_add_handleref(dwg, 5, h->absolute_ref, NULL);
}

int dwgwrite_v(const char *path, const char *spec, int ver);
int dwgwrite(const char *path, const char *spec) { return dwgwrite_v(path, spec, R_2000); }
int dwgwrite_v(const char *path, const char *spec, int ver) {
  remove(path);   /* an old file left by a crash made the write fail with an IO error */
  Dwg_Data *dwg = dwg_new_Document((Dwg_Version_Type)ver, 0, 0);
  if (!dwg) return 1;
  Dwg_Object *ms = dwg_model_space_object(dwg);
  if (!ms || !ms->tio.object) { dwg_free(dwg); free(dwg); return 2; }
  Dwg_Object_BLOCK_HEADER *hdr = ms->tio.object->tio.BLOCK_HEADER;
  Dwg_Object **ents = NULL; unsigned nents = 0, capents = 0;
  int entcolor = 0;   /* ACI for the entity just read; 0 = automatic (closed red (1), open green (3), text ByLayer) */
  unsigned entrgb = 0; /* 0xRRGGBB true color for the entity just read, 0 = none (R2004+ only) */
  char *copy = strdup(spec), *save = NULL;
  if (!copy) { dwg_free(dwg); free(dwg); return 3; }
  for (char *ln = strtok_r(copy, "\n", &save); ln; ln = strtok_r(NULL, "\n", &save)) {
    char *tk[600]; int n = 0; char *s2 = NULL;
    for (char *t = strtok_r(ln, "\t", &s2); t && n < 600; t = strtok_r(NULL, "\t", &s2)) tk[n++] = t;
    if (n < 2) continue;
    BITCODE_BL before = dwg->num_objects;
    int specaci = n >= 3 ? atoi(tk[2]) : 0; unsigned specrgb = n >= 4 ? (unsigned)strtoul(tk[3], NULL, 10) & 0xFFFFFF : 0;
    if (tk[0][0] == 'P' && n >= 7) {
      dwg_point_3d p = { atof(tk[4]), atof(tk[5]), atof(tk[6]) };
      if (!dwg_add_POINT(hdr, &p)) continue;
      entcolor = specaci > 0 && specaci != 256 ? specaci : 0; entrgb = specrgb;
    } else if (tk[0][0] == 'L' && n >= 8) {
      dwg_point_3d a = { atof(tk[4]), atof(tk[5]), 0 }, b = { atof(tk[6]), atof(tk[7]), 0 };
      if (!dwg_add_LINE(hdr, &a, &b)) continue;
      entcolor = specaci > 0 && specaci != 256 ? specaci : 3; entrgb = specrgb;
    } else if (tk[0][0] == 'W' && tk[0][1] == '3' && n >= 6) {
      int k = atoi(tk[5]); if (k < 2 || n < 6 + 3 * k) continue;
      dwg_point_3d *pts = malloc(sizeof(dwg_point_3d) * k); if (!pts) continue;
      int allz = 1; double z0 = 0;
      for (int i = 0; i < k; i++) {
        pts[i].x = atof(tk[6 + 3 * i]); pts[i].y = atof(tk[7 + 3 * i]);
        if (!strcmp(tk[8 + 3 * i], "nan")) { allz = 0; pts[i].z = 0; }
        else { pts[i].z = atof(tk[8 + 3 * i]); if (i == 0) z0 = pts[i].z; else if (pts[i].z != z0) allz = 0; }
      }
      if (allz) {
        dwg_point_2d *p2 = malloc(sizeof(dwg_point_2d) * k);
        if (!p2) { free(pts); continue; }
        for (int i = 0; i < k; i++) { p2[i].x = pts[i].x; p2[i].y = pts[i].y; }
        Dwg_Entity_LWPOLYLINE *w = dwg_add_LWPOLYLINE(hdr, k, p2); free(p2); free(pts);
        if (!w) continue;
        w->elevation = z0;
        if (z0 != 0) w->flag |= 8; /* flag bit: elevation field present */
        if (atoi(tk[4])) w->flag |= 512;
        entcolor = specaci > 0 && specaci != 256 ? specaci : (atoi(tk[4]) ? 1 : 3); entrgb = specrgb;
      } else {
        BITCODE_BL before3 = dwg->num_objects;
        Dwg_Entity_POLYLINE_3D *w = dwg_add_POLYLINE_3D(hdr, k, pts); free(pts);
        if (!w) continue;
        if (atoi(tk[4])) w->flag |= 1;
        entcolor = specaci > 0 && specaci != 256 ? specaci : (atoi(tk[4]) ? 1 : 3); entrgb = specrgb;
        for (BITCODE_BL i = before3; i < dwg->num_objects; i++) { // vertices share the polyline's layer
          Dwg_Object *o = &dwg->object[i];
          if (o->supertype == DWG_SUPERTYPE_ENTITY) setlayer(dwg, o, tk[1]);
        }
      }
    } else if (tk[0][0] == 'W' && tk[0][1] == 0 && n >= 6) {
      int k = atoi(tk[5]); if (k < 2 || n < 6 + 2 * k) continue;
      dwg_point_2d *pts = malloc(sizeof(dwg_point_2d) * k); if (!pts) continue;
      for (int i = 0; i < k; i++) { pts[i].x = atof(tk[6 + 2 * i]); pts[i].y = atof(tk[7 + 2 * i]); }
      Dwg_Entity_LWPOLYLINE *w = dwg_add_LWPOLYLINE(hdr, k, pts); free(pts);
      if (!w) continue;
      if (atoi(tk[4])) w->flag |= 512;
      entcolor = specaci > 0 && specaci != 256 ? specaci : (atoi(tk[4]) ? 1 : 3); entrgb = specrgb;
    } else if (tk[0][0] == 'C' && tk[0][1] == 0 && n >= 7) {
      dwg_point_3d p = { atof(tk[4]), atof(tk[5]), 0 };
      if (!dwg_add_CIRCLE(hdr, &p, atof(tk[6]))) continue;
      entcolor = specaci > 0 && specaci != 256 ? specaci : 3; entrgb = specrgb;
    } else if (tk[0][0] == 'A' && tk[0][1] == 0 && n >= 9) {
      dwg_point_3d p = { atof(tk[4]), atof(tk[5]), 0 };
      double a1 = atof(tk[7]) * M_PI / 180.0, a2 = atof(tk[8]) * M_PI / 180.0;   /* spec angles are DXF degrees */
      if (!dwg_add_ARC(hdr, &p, atof(tk[6]), a1, a2)) continue;
      entcolor = specaci > 0 && specaci != 256 ? specaci : 3; entrgb = specrgb;
    } else if (tk[0][0] == 'T' && n >= 8) {
      dwg_point_3d p = { atof(tk[4]), atof(tk[5]), 0 };
      if (!dwg_add_TEXT(hdr, tk[7], &p, atof(tk[6]))) continue;
      entcolor = specaci > 0 && specaci != 256 ? specaci : 0; entrgb = specrgb;
    } else continue;
    /* the entity just added is the last entity object; find it */
    for (BITCODE_BL i = dwg->num_objects; i > before; i--) {
      Dwg_Object *o = &dwg->object[i - 1];
      if (o->supertype == DWG_SUPERTYPE_ENTITY && o->fixedtype != DWG_TYPE_SEQEND && o->fixedtype != DWG_TYPE_VERTEX_2D && o->fixedtype != DWG_TYPE_VERTEX_3D && o->fixedtype != DWG_TYPE_VERTEX_MESH && o->fixedtype != DWG_TYPE_VERTEX_PFACE) {
        setlayer(dwg, o, tk[1]);
        if ((entcolor || entrgb) && (o->fixedtype == DWG_TYPE_POINT || o->fixedtype == DWG_TYPE_LINE || o->fixedtype == DWG_TYPE_LWPOLYLINE || o->fixedtype == DWG_TYPE_POLYLINE_3D || o->fixedtype == DWG_TYPE_TEXT || o->fixedtype == DWG_TYPE_CIRCLE || o->fixedtype == DWG_TYPE_ARC)) {
          if (entcolor) o->tio.entity->color.index = entcolor;
          if (entrgb && ver >= R_2004) o->tio.entity->color.rgb = 0xC3000000u | entrgb; /* true color: high byte is the method */
        }
        entcolor = 0; entrgb = 0;
        if (nents == capents) { capents = capents ? capents * 2 : 64; Dwg_Object **ne = realloc(ents, capents * sizeof *ents); if (!ne) break; ents = ne; }
        ents[nents++] = o; break; }
    }
  }
  free(copy);
  /* LibreDWG marks some entities "nolinks" (previous/next = handle -/+ 1). A layer created between two entities
     makes that wrong, and strict readers (DWG FastView) then fail with "Access file error". Write explicit links. */
  for (unsigned i = 0; i < nents; i++) {
    Dwg_Object_Entity *e = ents[i]->tio.entity;
    e->nolinks = 0;
    e->prev_entity = dwg_add_handleref(dwg, 4, i ? ents[i - 1]->handle.value : 0, ents[i]);
    e->next_entity = dwg_add_handleref(dwg, 4, i + 1 < nents ? ents[i + 1]->handle.value : 0, ents[i]);
  }
  free(ents);
  if (dwgw_pdmode >= 0) { dwg->header_vars.PDMODE = dwgw_pdmode; dwg->header_vars.PDSIZE = dwgw_pdsize; }
  int err = dwgw_dxf ? dxf_write_file(path, dwg, 0) : dwg_write_file(path, dwg);
  dwg_free(dwg); free(dwg);
  return err >= DWG_ERR_CRITICAL ? err : 0;
}
