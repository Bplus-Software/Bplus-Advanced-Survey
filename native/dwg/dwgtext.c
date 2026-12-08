/* Survey Navigator - GPLv3-or-later. Reads a DWG with LibreDWG and prints entities as text.
   Lines: "P\tlayer\taci\trgb\tx\ty\tz", "L\tlayer\taci\trgb\tx1\ty1\tx2\ty2",
   "W\tlayer\taci\trgb\tclosed\tn\tx\ty ..." (flat lwpolyline),
   "W3\tlayer\taci\trgb\tclosed\tn\tx\ty\tz ..." (polyline with elevations; z is "nan" when a vertex has none).
   aci: entity color index (0 ByBlock, 256 ByLayer, negative = layer off); rgb: 0xRRGGBB true color, 0 when none.
   Layers: "Y\tname\taci\trgb" (so ByLayer colors resolve).
   First line: "V\t<dwg version number>"; also "S\tcount" (other entities not read; may include objects inside block definitions), "T\tlayer\taci\trgb\tx\ty\th\ttext" (TEXT, MTEXT, ATTRIB). Errors: "E\t<code>". */
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "dwg.h"
#include "dwg_api.h"

typedef struct { char *b; size_t n, cap; } Buf;
static void put(Buf *B, const char *fmt, ...) {
  char tmp[512]; va_list ap; va_start(ap, fmt); int k = vsnprintf(tmp, sizeof tmp, fmt, ap); va_end(ap);
  if (k < 0) return; if (k >= (int)sizeof tmp) k = sizeof tmp - 1;
  if (B->n + k + 1 > B->cap) { B->cap = (B->cap + k + 1) * 2; B->b = realloc(B->b, B->cap); }
  memcpy(B->b + B->n, tmp, k); B->n += k; B->b[B->n] = 0;
}
/* 24-bit true color, or 0 when the color is a plain ACI / ByLayer / unset. */
static unsigned tc_rgb(const Dwg_Color *col) {
  if (!col) return 0;
  if (col->method == DWG_COLOR_METHOD_TRUECOLOR || (col->rgb >> 24) == 0xc3) return col->rgb & 0xFFFFFF;
  return 0;
}
static void layer(Buf *B, Dwg_Object *o) {
  int err = 0; char *l = NULL;
  if (o->tio.entity) l = dwg_ent_get_layer_name((const dwg_obj_ent *)o->tio.entity, &err);
  const char *s = (l && !err) ? l : "0";
  for (const char *p = s; *p; p++) put(B, "%c", (*p == '\t' || *p == '\n' || *p == '\r') ? ' ' : *p);
}
/* "\t<aci>\t<rgb>" for the entity's color. */
static void color(Buf *B, Dwg_Object *o) {
  Dwg_Color *col = o->tio.entity ? &o->tio.entity->color : NULL;
  put(B, "\t%d\t%u", col ? col->index : 256, col ? tc_rgb(col) : 0);
}
static void color_pair(Dwg_Object *o, int *aci, unsigned *rgb) {
  Dwg_Color *col = o->tio.entity ? &o->tio.entity->color : NULL;
  *aci = col ? col->index : 256; *rgb = col ? tc_rgb(col) : 0;
}

static void txt(Buf *B, const char *s) {
  for (const char *p = s; *p; p++) put(B, "%c", (*p == '\t' || *p == '\n' || *p == '\r') ? ' ' : *p);
}
/* Layer name sanitized into a caller buffer (for entities whose vertices arrive as later objects). */
static void layer_str(Dwg_Object *o, char *out, size_t n) {
  int err = 0; char *l = NULL;
  if (o->tio.entity) l = dwg_ent_get_layer_name((const dwg_obj_ent *)o->tio.entity, &err);
  const char *s = (l && !err) ? l : "0"; size_t i = 0;
  for (const char *p = s; *p && i + 1 < n; p++) { char c = *p; out[i++] = (c == '\t' || c == '\n' || c == '\r') ? ' ' : c; }
  out[i] = 0;
}

/* Vertices of an old-style POLYLINE_2D/3D being collected until its SEQEND. */
typedef struct { double x, y, z; int hasZ; } Vtx;
typedef struct { Vtx *v; size_t n, cap; char layer[256]; int closed, active; int aci; unsigned rgb; } Poly;
static void poly_flush(Buf *B, Poly *P) {
  if (!P->active) return;
  P->active = 0;
  if (P->n < 2) return;
  int anyZ = 0; for (size_t k = 0; k < P->n; k++) if (P->v[k].hasZ) anyZ = 1;
  put(B, anyZ ? "W3\t" : "W\t"); put(B, "%s", P->layer); put(B, "\t%d\t%u\t%d\t%u", P->aci, P->rgb, P->closed, (unsigned)P->n);
  for (size_t k = 0; k < P->n; k++) {
    put(B, "\t%.6f\t%.6f", P->v[k].x, P->v[k].y);
    if (anyZ) { if (P->v[k].hasZ) put(B, "\t%.6f", P->v[k].z); else put(B, "\tnan"); }
  }
  put(B, "\n");
}
static void poly_add(Poly *P, double x, double y, double z, int hasZ) {
  if (!P->active) return;
  if (P->n + 1 > P->cap) { P->cap = (P->cap + 32) * 2; P->v = realloc(P->v, P->cap * sizeof(Vtx)); }
  P->v[P->n].x = x; P->v[P->n].y = y; P->v[P->n].z = z; P->v[P->n].hasZ = hasZ; P->n++;
}
/* returns malloc'd text, caller frees with free(); NULL on out-of-memory */
char *dwgtext(const char *path) {
  Buf B = {0}; Dwg_Data dwg; memset(&dwg, 0, sizeof dwg);
  int err = dwg_read_file(path, &dwg);
  if (err >= DWG_ERR_CRITICAL || dwg.num_objects == 0) { put(&B, "E\t%d\n", err); return B.b; }
  put(&B, "V\t%d\n", (int)dwg.header.version);
  for (BITCODE_BL i = 0; i < dwg.num_objects; i++) { // layer table first, so ByLayer colors resolve
    Dwg_Object *o = &dwg.object[i];
    if (o->supertype != DWG_SUPERTYPE_OBJECT || !o->tio.object || o->fixedtype != DWG_TYPE_LAYER) continue;
    Dwg_Object_LAYER *ly = o->tio.object->tio.LAYER; if (!ly || !ly->name) continue;
    put(&B, "Y\t"); txt(&B, (const char *)ly->name); put(&B, "\t%d\t%u\n", ly->color.index, tc_rgb(&ly->color));
  }
  for (BITCODE_BL i = 0; i < dwg.num_objects; i++) { // paper-space layouts: "G name paperWidthMm paperHeightMm"
    Dwg_Object *o = &dwg.object[i];
    if (o->supertype != DWG_SUPERTYPE_OBJECT || !o->tio.object || o->fixedtype != DWG_TYPE_LAYOUT) continue;
    Dwg_Object_LAYOUT *lo = o->tio.object->tio.LAYOUT; if (!lo || !lo->layout_name) continue;
    put(&B, "G\t"); txt(&B, (const char *)lo->layout_name);
    put(&B, "\t%.1f\t%.1f\n", lo->plotsettings.paper_width, lo->plotsettings.paper_height);
  }
  unsigned skipped = 0; Poly P = {0}; double poly2d_elev = 0;
  for (BITCODE_BL i = 0; i < dwg.num_objects; i++) {
    Dwg_Object *o = &dwg.object[i];
    if (o->supertype != DWG_SUPERTYPE_ENTITY || !o->tio.entity) continue;
    switch (o->fixedtype) {
      case DWG_TYPE_POINT: { Dwg_Entity_POINT *p = o->tio.entity->tio.POINT; if (!p) break;
        put(&B, "P\t"); layer(&B, o); color(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\n", p->x, p->y, p->z); break; }
      case DWG_TYPE_LINE: { Dwg_Entity_LINE *l = o->tio.entity->tio.LINE; if (!l) break;
        put(&B, "L\t"); layer(&B, o); color(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t%.6f\n", l->start.x, l->start.y, l->end.x, l->end.y); break; }
      case DWG_TYPE_LWPOLYLINE: { Dwg_Entity_LWPOLYLINE *w = o->tio.entity->tio.LWPOLYLINE; if (!w || !w->points) break;
        if (w->elevation != 0) { // flat LWPOLYLINE keeps 2D record; non-zero elevation becomes per-vertex Z
          put(&B, "W3\t"); layer(&B, o); color(&B, o); put(&B, "\t%d\t%u", (w->flag & 512) ? 1 : 0, (unsigned)w->num_points);
          for (BITCODE_BL k = 0; k < w->num_points; k++) put(&B, "\t%.6f\t%.6f\t%.6f", w->points[k].x, w->points[k].y, w->elevation);
          put(&B, "\n"); break; }
        put(&B, "W\t"); layer(&B, o); color(&B, o); put(&B, "\t%d\t%u", (w->flag & 512) ? 1 : 0, (unsigned)w->num_points);
        for (BITCODE_BL k = 0; k < w->num_points; k++) put(&B, "\t%.6f\t%.6f", w->points[k].x, w->points[k].y);
        put(&B, "\n"); break; }
      case DWG_TYPE_POLYLINE_2D: case DWG_TYPE_POLYLINE_3D: { // old-style polyline: vertices follow as separate objects until SEQEND
        poly_flush(&B, &P);
        P.active = 1; P.n = 0; layer_str(o, P.layer, sizeof P.layer); color_pair(o, &P.aci, &P.rgb);
        if (o->fixedtype == DWG_TYPE_POLYLINE_2D) { Dwg_Entity_POLYLINE_2D *w = o->tio.entity->tio.POLYLINE_2D; P.closed = (w && (w->flag & 1)) ? 1 : 0; poly2d_elev = w ? w->elevation : 0; }
        else { Dwg_Entity_POLYLINE_3D *w = o->tio.entity->tio.POLYLINE_3D; P.closed = (w && (w->flag & 1)) ? 1 : 0; poly2d_elev = 0; }
        break; }
      case DWG_TYPE_VERTEX_2D: { if (!P.active) break; Dwg_Entity_VERTEX_2D *v = o->tio.entity->tio.VERTEX_2D; if (!v) break;
        poly_add(&P, v->point.x, v->point.y, poly2d_elev, poly2d_elev != 0); break; }
      case DWG_TYPE_VERTEX_3D: { if (!P.active) break; Dwg_Entity_VERTEX_3D *v = o->tio.entity->tio.VERTEX_3D; if (!v) break;
        poly_add(&P, v->point.x, v->point.y, v->point.z, 1); break; }
      case DWG_TYPE_SEQEND: poly_flush(&B, &P); break;
      case DWG_TYPE_CIRCLE: { Dwg_Entity_CIRCLE *e = o->tio.entity->tio.CIRCLE; if (!e) break;
        put(&B, "C\t"); layer(&B, o); color(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\n", e->center.x, e->center.y, e->radius); break; }
      case DWG_TYPE_ARC: { Dwg_Entity_ARC *e = o->tio.entity->tio.ARC; if (!e) break;
        put(&B, "A\t"); layer(&B, o); color(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\n", e->center.x, e->center.y, e->radius, e->start_angle * 180.0 / 3.14159265358979323846, e->end_angle * 180.0 / 3.14159265358979323846); break; }
      case DWG_TYPE_TEXT: { Dwg_Entity_TEXT *t = o->tio.entity->tio.TEXT; if (!t || !t->text_value) break;
        put(&B, "T\t"); layer(&B, o); color(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x, t->ins_pt.y, t->height); txt(&B, (const char *)t->text_value); put(&B, "\n"); break; }
      case DWG_TYPE_ATTRIB: { Dwg_Entity_ATTRIB *t = o->tio.entity->tio.ATTRIB; if (!t || !t->text_value) break;
        put(&B, "T\t"); layer(&B, o); color(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x, t->ins_pt.y, t->height); txt(&B, (const char *)t->text_value); put(&B, "\n"); break; }
      case DWG_TYPE_MTEXT: { Dwg_Entity_MTEXT *t = o->tio.entity->tio.MTEXT; if (!t || !t->text) break;
        put(&B, "T\t"); layer(&B, o); color(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x, t->ins_pt.y, t->text_height); txt(&B, (const char *)t->text); put(&B, "\n"); break; }
      case DWG_TYPE_ENDBLK: case DWG_TYPE_BLOCK: case DWG_TYPE_ATTDEF: case DWG_TYPE_VIEWPORT:
      case DWG_TYPE_VERTEX_MESH: case DWG_TYPE_VERTEX_PFACE: case DWG_TYPE_VERTEX_PFACE_FACE: break;
      default: skipped++; break;
    }
  }
  poly_flush(&B, &P);
  free(P.v);
  put(&B, "S\t%u\n", skipped);
  dwg_free(&dwg);
  return B.b;
}
