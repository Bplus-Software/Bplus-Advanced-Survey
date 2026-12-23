/* Survey Navigator - GPLv3-or-later. Reads a DWG with LibreDWG and prints entities as text.
   Lines: "P\tlayer\taci\trgb\tx\ty\tz", "L\tlayer\taci\trgb\tx1\ty1\tx2\ty2",
   "W\tlayer\taci\trgb\tclosed\tn\tx\ty ..." (flat lwpolyline),
   "W3\tlayer\taci\trgb\tclosed\tn\tx\ty\tz ..." (polyline with elevations; z is "nan" when a vertex has none).
   "WB\tlayer\taci\trgb\tclosed\tn\telev\tx\ty\tbulge ..." (curved lightweight polyline).
   aci: entity color index (0 ByBlock, 256 ByLayer, negative = layer off); rgb: 0xRRGGBB true color, 0 when none.
   Layers: "Y\tname\taci\trgb" (so ByLayer colors resolve).
   Blocks (approved Dec 9): "B\tname\tbaseX\tbaseY" opens a definition; member entity records (and nested
   "I" inserts) follow with coordinates relative to the base point; "b" closes it. Anonymous blocks (*D...)
   are emitted; the model/paper space headers are not. Block members no longer appear as loose entities.
   Inserts: "I\tlayer\taci\trgb\tname\tx\ty\tsx\tsy\trotDeg\tncols\tnrows\tcolspacing\trowspacing"
   (plain INSERT has nc=nr=1, spacings 0).
   Hatches (approved Dec 9): "F\tlayer\taci\trgb\tsolid\tpattern\tangleDeg\tscale" starts a hatch;
   "h\tn\tx\ty ..." adds a closed boundary ring (first is the outer ring, rest are islands; arcs, bulges
   and ellipses are tessellated, splines approximated by fit/control points);
   "d\tangleDeg\tbaseX\tbaseY\toffX\toffY\tk\tdash1 ..." adds a pattern definition line.
   First line: "V\t<dwg version number>"; also "S\tcount" (other entities not read), "T\tlayer\taci\trgb\tx\ty\th\ttext" (TEXT, MTEXT, ATTRIB). Errors: "E\t<code>". */
#include <math.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "dwg.h"
#include "dwg_api.h"

#define DEG(x) ((x) * 180.0 / 3.14159265358979323846)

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

/* Appends one UTF-16LE code unit as UTF-8. */
static void put_u16(Buf *B, unsigned u) {
  if (u < 0x80) put(B, "%c", (char)u);
  else if (u < 0x800) put(B, "%c%c", (char)(0xC0 | (u >> 6)), (char)(0x80 | (u & 63)));
  else put(B, "%c%c%c", (char)(0xE0 | (u >> 12)), (char)(0x80 | ((u >> 6) & 63)), (char)(0x80 | (u & 63)));
}
static void txt(Buf *B, const char *s) {
  const unsigned char *u = (const unsigned char *)s;
  if (u[0] && !u[1]) {   // UTF-16LE bytes in a char* (LibreDWG R2007 text_value path, his AC1021 Dec 10): decode until a 00 00 unit
    for (size_t k = 0; u[k] || u[k + 1]; k += 2) {
      unsigned w = u[k] | ((unsigned)u[k + 1] << 8);
      if (w >= 0xD800 && w <= 0xDBFF && (u[k + 2] || u[k + 3])) {   // surrogate pair
        unsigned w2 = u[k + 2] | ((unsigned)u[k + 3] << 8);
        if (w2 >= 0xDC00 && w2 <= 0xDFFF) {
          unsigned cp = 0x10000 + ((w - 0xD800) << 10) + (w2 - 0xDC00);
          put(B, "%c%c%c%c", (char)(0xF0 | (cp >> 18)), (char)(0x80 | ((cp >> 12) & 63)), (char)(0x80 | ((cp >> 6) & 63)), (char)(0x80 | (cp & 63)));
          k += 2; continue;
        }
      }
      if (w == '\t' || w == '\n' || w == '\r') w = ' ';
      put_u16(B, w);
    }
    return;
  }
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
/* Sanitized + UTF-8 decoded into out (handles the UTF-16LE-in-char* case). Returns out. */
static char *dec_utf8(char *out, size_t n, const char *s) {
  size_t i = 0;
  const unsigned char *u = (const unsigned char *)s;
  if (u[0] && !u[1]) {   // UTF-16LE bytes (LibreDWG 0.15 R2007 name path): "*Model_Space" must survive whole (his AC1021, Dec 10)
    for (size_t k = 0; (u[k] || u[k + 1]) && i + 4 < n; k += 2) {
      unsigned w = u[k] | ((unsigned)u[k + 1] << 8);
      if (w == '\t' || w == '\n' || w == '\r') w = ' ';
      if (w < 0x80) out[i++] = (char)w;
      else if (w < 0x800) { out[i++] = (char)(0xC0 | (w >> 6)); out[i++] = (char)(0x80 | (w & 63)); }
      else { out[i++] = (char)(0xE0 | (w >> 12)); out[i++] = (char)(0x80 | ((w >> 6) & 63)); out[i++] = (char)(0x80 | (w & 63)); }
    }
    out[i] = 0; return out;
  }
  for (const char *p = s; *p && i + 1 < n; p++) { char c = *p; out[i++] = (c == '\t' || c == '\n' || c == '\r') ? ' ' : c; }
  out[i] = 0; return out;
}
/* Sanitized BLOCK_HEADER name into buf; NULL when not resolvable. */
static const char *bh_name(Dwg_Object *hdrObj, char *buf, size_t n) {
  int err = 0; char *s;
  if (!hdrObj || hdrObj->supertype != DWG_SUPERTYPE_OBJECT || !hdrObj->tio.object
      || hdrObj->fixedtype != DWG_TYPE_BLOCK_HEADER) return NULL;
  s = dwg_obj_block_header_get_name(hdrObj->tio.object->tio.BLOCK_HEADER, &err);
  if (err || !s) return NULL;
  return dec_utf8(buf, n, s);
}
/* Unique emission name for a block header: anonymous blocks ("*..." names, which LibreDWG 0.15
   can decode truncated, e.g. "*D" or "*") get "@<handle>" appended so definitions stay distinct and
   inserts resolve to their own definition. Real names pass through unchanged. */
static const char *bh_uname(Dwg_Object *hdrObj, char *buf, size_t n) {
  const char *nm = bh_name(hdrObj, buf, n);
  if (!nm || !*nm) return NULL;
  if (nm[0] == '*') { size_t l = strlen(buf); snprintf(buf + l, n - l, "@%lu", (unsigned long)hdrObj->handle.value); }
  return buf;
}
static int is_space_name(const char *nm) {
  return nm && (!strncasecmp(nm, "*Model_Space", 12) || !strncasecmp(nm, "*Paper_Space", 12));
}
/* 1 when the entity lives inside a block definition (owner is a non-space BLOCK_HEADER). */
static int is_block_member(Dwg_Object *o) {
  if (!o->tio.entity) return 0;
  BITCODE_H ow = o->tio.entity->ownerhandle;
  if (!ow || !ow->obj) return 0;
  char buf[300]; const char *nm = bh_name(ow->obj, buf, sizeof buf); // raw name: space check before uniquing
  return nm && !is_space_name(nm);
}

/* Vertices of an old-style POLYLINE_2D/3D being collected until its SEQEND. */
typedef struct { double x, y, z; int hasZ; } Vtx;
typedef struct { Vtx *v; size_t n, cap; char layer[256]; int closed, active; int aci; unsigned rgb; } Poly;
static void poly_flush(Buf *B, Poly *P, double bx, double by) {
  if (!P->active) return;
  P->active = 0;
  if (P->n < 2) return;
  int anyZ = 0; for (size_t k = 0; k < P->n; k++) if (P->v[k].hasZ) anyZ = 1;
  put(B, anyZ ? "W3\t" : "W\t"); put(B, "%s", P->layer); put(B, "\t%d\t%u\t%d\t%u", P->aci, P->rgb, P->closed, (unsigned)P->n);
  for (size_t k = 0; k < P->n; k++) {
    put(B, "\t%.6f\t%.6f", P->v[k].x - bx, P->v[k].y - by);
    if (anyZ) { if (P->v[k].hasZ) put(B, "\t%.6f", P->v[k].z); else put(B, "\tnan"); }
  }
  put(B, "\n");
}
static void poly_add(Poly *P, double x, double y, double z, int hasZ) {
  if (!P->active) return;
  if (P->n + 1 > P->cap) { P->cap = (P->cap + 32) * 2; P->v = realloc(P->v, P->cap * sizeof(Vtx)); }
  P->v[P->n].x = x; P->v[P->n].y = y; P->v[P->n].z = z; P->v[P->n].hasZ = hasZ; P->n++;
}

/* Hatch boundary tessellation: simple growable double buffer of x,y pairs. */
typedef struct { double *d; size_t n, cap; } Ring;
static void ring_add(Ring *R, double x, double y) {
  if (R->n + 2 > R->cap) { R->cap = (R->cap + 64) * 2; R->d = realloc(R->d, R->cap * sizeof(double)); }
  R->d[R->n++] = x; R->d[R->n++] = y;
}
/* Append an arc from (x0,y0) to (x1,y1) with DXF bulge b (tangent of quarter of the sweep). */
static void ring_bulge(Ring *R, double x0, double y0, double x1, double y1, double b) {
  double sweep = 4.0 * atan(b);
  int steps = (int)(fabs(sweep) / (15.0 * 3.14159265358979323846 / 180.0)) + 1;
  if (steps > 256) steps = 256;
  double dx = x1 - x0, dy = y1 - y0;
  double chord = hypot(dx, dy); if (chord < 1e-12) return;
  double r = chord / (2.0 * sin(sweep / 2.0));
  double mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
  double h = r * cos(sweep / 2.0); /* signed distance from chord midpoint to center */
  double cx = mx + h * (-dy / chord), cy = my + h * (dx / chord);
  double a0 = atan2(y0 - cy, x0 - cx);
  for (int k = 1; k <= steps; k++) {
    double a = a0 + sweep * k / steps;
    ring_add(R, cx + fabs(r) * cos(a), cy + fabs(r) * sin(a));
  }
}
/* Append an arc/ellipse sampled from parametric angle a0 to a1 (radians, CCW when ccw!=0). */
static void ring_arc(Ring *R, double cx, double cy, double rx, double ry, double rot,
                     double a0, double a1, int ccw) {
  if (ccw) { while (a1 <= a0) a1 += 2 * 3.14159265358979323846; }
  else { while (a1 >= a0) a1 -= 2 * 3.14159265358979323846; }
  double sweep = a1 - a0;
  int steps = (int)(fabs(sweep) / (15.0 * 3.14159265358979323846 / 180.0)) + 1;
  if (steps > 256) steps = 256;
  for (int k = 0; k <= steps; k++) {
    double a = a0 + sweep * k / steps;
    double ex = rx * cos(a), ey = ry * sin(a);
    ring_add(R, cx + ex * cos(rot) - ey * sin(rot), cy + ex * sin(rot) + ey * cos(rot));
  }
}

static void emit_insert(Buf *B, Dwg_Object *o, Dwg_Entity_INSERT *in, double bx, double by) {
  char nb[300]; const char *nm = NULL;
  if (in->block_header && in->block_header->obj) nm = bh_uname(in->block_header->obj, nb, sizeof nb);
  if (!nm && in->block_name && *in->block_name) { /* pre-R2.0 fallback */
    size_t i = 0; for (const char *p = in->block_name; *p && i + 1 < sizeof nb; p++) { char c = *p; nb[i++] = (c=='\t'||c=='\n'||c=='\r') ? ' ' : c; } nb[i] = 0; nm = nb;
  }
  if (!nm || !*nm) return;
  put(B, "I\t"); layer(B, o); color(B, o);
  put(B, "\t%s\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%d\t%d\t%.6f\t%.6f\n", nm,
      in->ins_pt.x - bx, in->ins_pt.y - by, in->scale.x, in->scale.y, DEG(in->rotation),
      in->num_cols > 0 ? (int)in->num_cols : 1, in->num_rows > 0 ? (int)in->num_rows : 1,
      in->col_spacing, in->row_spacing);
}

static void emit_hatch(Buf *B, Dwg_Object *o, Dwg_Entity_HATCH *h, double bx, double by, unsigned *skipped) {
  if (!h->num_paths || !h->paths) { (*skipped)++; return; }
  unsigned rings = 0;
  /* Header first; rings and deflines follow. Count a usable ring before committing the header. */
  Buf tmp = {0};
  for (BITCODE_BL i = 0; i < h->num_paths; i++) {
    Dwg_HATCH_Path *p = &h->paths[i];
    Ring R = {0};
    if (p->flag & 2) { /* polyline path */
      for (BITCODE_BL k = 0; k < p->num_segs_or_paths; k++) {
        double x = p->polyline_paths[k].point.x, y = p->polyline_paths[k].point.y;
        ring_add(&R, x, y);
        double bl = p->bulges_present ? p->polyline_paths[k].bulge : 0;
        if (bl != 0) {
          int last = (k + 1 == p->num_segs_or_paths);
          if (!last) ring_bulge(&R, x, y, p->polyline_paths[k + 1].point.x, p->polyline_paths[k + 1].point.y, bl);
          else if (p->closed && p->num_segs_or_paths > 1) ring_bulge(&R, x, y, p->polyline_paths[0].point.x, p->polyline_paths[0].point.y, bl);
        }
      }
    } else {
      for (BITCODE_BL k = 0; k < p->num_segs_or_paths; k++) {
        Dwg_HATCH_PathSeg *s = &p->segs[k];
        if (s->curve_type == 1) { /* line */
          if (R.n == 0) ring_add(&R, s->first_endpoint.x, s->first_endpoint.y);
          ring_add(&R, s->second_endpoint.x, s->second_endpoint.y);
        } else if (s->curve_type == 2) { /* circular arc */
          ring_arc(&R, s->center.x, s->center.y, s->radius, s->radius, 0, s->start_angle, s->end_angle, s->is_ccw);
        } else if (s->curve_type == 3) { /* elliptical arc: endpoint = major axis vector from center */
          double mj = hypot(s->endpoint.x, s->endpoint.y);
          double rot = atan2(s->endpoint.y, s->endpoint.x);
          ring_arc(&R, s->center.x, s->center.y, mj, mj * s->minor_major_ratio, rot, s->start_angle, s->end_angle, s->is_ccw);
        } else if (s->curve_type == 4) { /* spline: fit points, else control points (approximation, flagged) */
          if (s->num_fitpts && s->fitpts) { for (BITCODE_BL q = 0; q < s->num_fitpts; q++) ring_add(&R, s->fitpts[q].x, s->fitpts[q].y); }
          else if (s->num_control_points && s->control_points) { for (BITCODE_BL q = 0; q < s->num_control_points; q++) ring_add(&R, s->control_points[q].point.x, s->control_points[q].point.y); }
        }
      }
    }
    if (R.n >= 6) { /* at least 3 points */
      /* close the ring */
      if (fabs(R.d[0] - R.d[R.n - 2]) > 1e-9 || fabs(R.d[1] - R.d[R.n - 1]) > 1e-9) ring_add(&R, R.d[0], R.d[1]);
      put(&tmp, "h\t%u", (unsigned)(R.n / 2));
      for (size_t k = 0; k < R.n; k += 2) put(&tmp, "\t%.6f\t%.6f", R.d[k] - bx, R.d[k + 1] - by);
      put(&tmp, "\n");
      rings++;
    }
    free(R.d);
  }
  if (!rings) { free(tmp.b); (*skipped)++; return; }
  put(B, "F\t"); layer(B, o); color(B, o);
  put(B, "\t%d\t", h->is_solid_fill || h->is_gradient_fill ? 1 : 0);
  txt(B, h->name ? (const char *)h->name : (h->is_solid_fill ? "SOLID" : ""));
  put(B, "\t%.6f\t%.6f\n", DEG(h->angle), h->scale_spacing > 0 ? h->scale_spacing : 1.0);
  put(B, "%s", tmp.b ? tmp.b : "");
  free(tmp.b);
  for (BITCODE_BL i = 0; i < h->num_deflines; i++) {
    Dwg_HATCH_DefLine *dl = &h->deflines[i];
    put(B, "d\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%d", DEG(dl->angle), dl->pt0.x - bx, dl->pt0.y - by,
        dl->offset.x, dl->offset.y, (int)dl->num_dashes);
    for (BITCODE_BS q = 0; q < dl->num_dashes; q++) put(B, "\t%.6f", dl->dashes[q]);
    put(B, "\n");
  }
}

/* Emit one entity's record(s); bx/by subtracted (block base point, 0 in model space). */
static void emit_ent(Buf *B, Dwg_Object *o, unsigned *skipped, Poly *P, double *poly2d_elev, double bx, double by) {
  if (o->supertype != DWG_SUPERTYPE_ENTITY || !o->tio.entity) return;
  switch (o->fixedtype) {
    case DWG_TYPE_POINT: { Dwg_Entity_POINT *p = o->tio.entity->tio.POINT; if (!p) break;
      put(B, "P\t"); layer(B, o); color(B, o); put(B, "\t%.6f\t%.6f\t%.6f\n", p->x - bx, p->y - by, p->z); break; }
    case DWG_TYPE_LINE: { Dwg_Entity_LINE *l = o->tio.entity->tio.LINE; if (!l) break;
      put(B, "L\t"); layer(B, o); color(B, o); put(B, "\t%.6f\t%.6f\t%.6f\t%.6f\n", l->start.x - bx, l->start.y - by, l->end.x - bx, l->end.y - by); break; }
    case DWG_TYPE_LWPOLYLINE: { Dwg_Entity_LWPOLYLINE *w = o->tio.entity->tio.LWPOLYLINE; if (!w || !w->points) break;
      /* Curvature belongs to the start vertex, including the last vertex of a closed loop. */
      unsigned closed = (w->flag & 512) ? 1 : 0;
      unsigned segments = w->num_points > 1 ? (unsigned)w->num_points - !closed : 0;
      unsigned last = w->num_bulges < segments ? (unsigned)w->num_bulges : segments;
      int curved = 0;
      if (w->bulges) for (unsigned k = 0; k < last; k++) {
        if (isfinite(w->bulges[k]) && w->bulges[k] != 0) { curved = 1; break; }
      }
      if (curved) {
        put(B, "WB\t"); layer(B, o); color(B, o);
        put(B, "\t%u\t%u\t%.17g", closed, (unsigned)w->num_points, w->elevation);
        for (BITCODE_BL k = 0; k < w->num_points; k++) {
          double b = k < last && isfinite(w->bulges[k]) ? w->bulges[k] : 0;
          put(B, "\t%.17g\t%.17g\t%.17g", w->points[k].x - bx, w->points[k].y - by, b);
        }
        put(B, "\n"); break;
      }
      if (w->elevation != 0) { // flat LWPOLYLINE keeps 2D record; non-zero elevation becomes per-vertex Z
        put(B, "W3\t"); layer(B, o); color(B, o); put(B, "\t%d\t%u", (w->flag & 512) ? 1 : 0, (unsigned)w->num_points);
        for (BITCODE_BL k = 0; k < w->num_points; k++) put(B, "\t%.6f\t%.6f\t%.6f", w->points[k].x - bx, w->points[k].y - by, w->elevation);
        put(B, "\n"); break; }
      put(B, "W\t"); layer(B, o); color(B, o); put(B, "\t%d\t%u", (w->flag & 512) ? 1 : 0, (unsigned)w->num_points);
      for (BITCODE_BL k = 0; k < w->num_points; k++) put(B, "\t%.6f\t%.6f", w->points[k].x - bx, w->points[k].y - by);
      put(B, "\n"); break; }
    case DWG_TYPE_POLYLINE_2D: case DWG_TYPE_POLYLINE_3D: { // old-style polyline: vertices follow as separate objects until SEQEND
      poly_flush(B, P, bx, by);
      P->active = 1; P->n = 0; layer_str(o, P->layer, sizeof P->layer); color_pair(o, &P->aci, &P->rgb);
      if (o->fixedtype == DWG_TYPE_POLYLINE_2D) { Dwg_Entity_POLYLINE_2D *w = o->tio.entity->tio.POLYLINE_2D; P->closed = (w && (w->flag & 1)) ? 1 : 0; *poly2d_elev = w ? w->elevation : 0; }
      else { Dwg_Entity_POLYLINE_3D *w = o->tio.entity->tio.POLYLINE_3D; P->closed = (w && (w->flag & 1)) ? 1 : 0; *poly2d_elev = 0; }
      break; }
    case DWG_TYPE_VERTEX_2D: { if (!P->active) break; Dwg_Entity_VERTEX_2D *v = o->tio.entity->tio.VERTEX_2D; if (!v) break;
      poly_add(P, v->point.x, v->point.y, *poly2d_elev, *poly2d_elev != 0); break; }
    case DWG_TYPE_VERTEX_3D: { if (!P->active) break; Dwg_Entity_VERTEX_3D *v = o->tio.entity->tio.VERTEX_3D; if (!v) break;
      poly_add(P, v->point.x, v->point.y, v->point.z, 1); break; }
    case DWG_TYPE_SEQEND: poly_flush(B, P, bx, by); break;
    case DWG_TYPE_CIRCLE: { Dwg_Entity_CIRCLE *e = o->tio.entity->tio.CIRCLE; if (!e) break;
      put(B, "C\t"); layer(B, o); color(B, o); put(B, "\t%.6f\t%.6f\t%.6f\n", e->center.x - bx, e->center.y - by, e->radius); break; }
    case DWG_TYPE_ARC: { Dwg_Entity_ARC *e = o->tio.entity->tio.ARC; if (!e) break;
      put(B, "A\t"); layer(B, o); color(B, o); put(B, "\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\n", e->center.x - bx, e->center.y - by, e->radius, DEG(e->start_angle), DEG(e->end_angle)); break; }
    case DWG_TYPE_TEXT: { Dwg_Entity_TEXT *t = o->tio.entity->tio.TEXT; if (!t || !t->text_value) break;
      put(B, "T\t"); layer(B, o); color(B, o); put(B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x - bx, t->ins_pt.y - by, t->height); txt(B, (const char *)t->text_value); put(B, "\n"); break; }
    case DWG_TYPE_ATTRIB: { Dwg_Entity_ATTRIB *t = o->tio.entity->tio.ATTRIB; if (!t || !t->text_value) break;
      put(B, "T\t"); layer(B, o); color(B, o); put(B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x - bx, t->ins_pt.y - by, t->height); txt(B, (const char *)t->text_value); put(B, "\n"); break; }
    case DWG_TYPE_MTEXT: { Dwg_Entity_MTEXT *t = o->tio.entity->tio.MTEXT; if (!t || !t->text) break;
      put(B, "T\t"); layer(B, o); color(B, o); put(B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x - bx, t->ins_pt.y - by, t->text_height); txt(B, (const char *)t->text); put(B, "\n"); break; }
    case DWG_TYPE_INSERT: { Dwg_Entity_INSERT *in = o->tio.entity->tio.INSERT; if (!in) break;
      emit_insert(B, o, in, bx, by); break; }
    case DWG_TYPE_MINSERT: { Dwg_Entity_MINSERT *in = o->tio.entity->tio.MINSERT; if (!in) break;
      emit_insert(B, o, (Dwg_Entity_INSERT *)in, bx, by); break; }
    case DWG_TYPE_HATCH: { Dwg_Entity_HATCH *hh = o->tio.entity->tio.HATCH; if (!hh) { (*skipped)++; break; }
      emit_hatch(B, o, hh, bx, by, skipped); break; }
    case DWG_TYPE_ENDBLK: case DWG_TYPE_BLOCK: case DWG_TYPE_ATTDEF: case DWG_TYPE_VIEWPORT:
    case DWG_TYPE_VERTEX_MESH: case DWG_TYPE_VERTEX_PFACE: case DWG_TYPE_VERTEX_PFACE_FACE: break;
    default: (*skipped)++; break;
  }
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
  unsigned skipped = 0; double dummy_elev = 0;
  // Block definitions: "B name baseX baseY", member records relative to the base, "b" closes.
  for (BITCODE_BL i = 0; i < dwg.num_objects; i++) {
    Dwg_Object *o = &dwg.object[i];
    if (o->supertype != DWG_SUPERTYPE_OBJECT || !o->tio.object || o->fixedtype != DWG_TYPE_BLOCK_HEADER) continue;
    Dwg_Object_BLOCK_HEADER *bh = o->tio.object->tio.BLOCK_HEADER; if (!bh) continue;
    char nb[300]; const char *nm = bh_uname(o, nb, sizeof nb);
    if (!nm || !*nm || is_space_name(nm)) continue;
    if (bh->xref_pname && *(char *)bh->xref_pname) continue; // xref-dependent: geometry not in this file
    unsigned bskipped = 0; Poly BP = {0};
    put(&B, "B\t%s\t%.6f\t%.6f\n", nm, bh->base_pt.x, bh->base_pt.y);
    for (Dwg_Object *e = get_first_owned_entity(o); e; e = get_next_owned_entity(o, e))
      emit_ent(&B, e, &bskipped, &BP, &dummy_elev, bh->base_pt.x, bh->base_pt.y);
    poly_flush(&B, &BP, bh->base_pt.x, bh->base_pt.y);
    free(BP.v);
    put(&B, "b\n");
    skipped += bskipped;
  }
  Poly P = {0}; double poly2d_elev = 0;
  for (BITCODE_BL i = 0; i < dwg.num_objects; i++) {
    Dwg_Object *o = &dwg.object[i];
    if (o->supertype != DWG_SUPERTYPE_ENTITY || !o->tio.entity) continue;
    if (is_block_member(o)) continue; // emitted under its "B" record instead
    emit_ent(&B, o, &skipped, &P, &poly2d_elev, 0, 0);
  }
  poly_flush(&B, &P, 0, 0);
  free(P.v);
  put(&B, "S\t%u\n", skipped);
  dwg_free(&dwg);
  return B.b;
}
