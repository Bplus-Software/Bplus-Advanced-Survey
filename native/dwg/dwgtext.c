/* Survey Navigator - GPLv3-or-later. Reads a DWG with LibreDWG and prints entities as text.
   Lines: "P\tlayer\tx\ty\tz", "L\tlayer\tx1\ty1\tx2\ty2", "W\tlayer\tclosed\tn\tx\ty ..." (lwpolyline).
   First line: "V\t<dwg version number>"; also "S\tcount" (other entities not read; may include objects inside block definitions), "T\tlayer\tx\ty\th\ttext" (TEXT, MTEXT, ATTRIB). Errors: "E\t<code>". */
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
static void layer(Buf *B, Dwg_Object *o) {
  int err = 0; char *l = NULL;
  if (o->tio.entity) l = dwg_ent_get_layer_name((const dwg_obj_ent *)o->tio.entity, &err);
  const char *s = (l && !err) ? l : "0";
  for (const char *p = s; *p; p++) put(B, "%c", (*p == '\t' || *p == '\n' || *p == '\r') ? ' ' : *p);
}

static void txt(Buf *B, const char *s) {
  for (const char *p = s; *p; p++) put(B, "%c", (*p == '\t' || *p == '\n' || *p == '\r') ? ' ' : *p);
}
/* returns malloc'd text, caller frees with free(); NULL on out-of-memory */
char *dwgtext(const char *path) {
  Buf B = {0}; Dwg_Data dwg; memset(&dwg, 0, sizeof dwg);
  int err = dwg_read_file(path, &dwg);
  if (err >= DWG_ERR_CRITICAL || dwg.num_objects == 0) { put(&B, "E\t%d\n", err); return B.b; }
  put(&B, "V\t%d\n", (int)dwg.header.version);
  unsigned skipped = 0;
  for (BITCODE_BL i = 0; i < dwg.num_objects; i++) {
    Dwg_Object *o = &dwg.object[i];
    if (o->supertype != DWG_SUPERTYPE_ENTITY || !o->tio.entity) continue;
    switch (o->fixedtype) {
      case DWG_TYPE_POINT: { Dwg_Entity_POINT *p = o->tio.entity->tio.POINT; if (!p) break;
        put(&B, "P\t"); layer(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\n", p->x, p->y, p->z); break; }
      case DWG_TYPE_LINE: { Dwg_Entity_LINE *l = o->tio.entity->tio.LINE; if (!l) break;
        put(&B, "L\t"); layer(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t%.6f\n", l->start.x, l->start.y, l->end.x, l->end.y); break; }
      case DWG_TYPE_LWPOLYLINE: { Dwg_Entity_LWPOLYLINE *w = o->tio.entity->tio.LWPOLYLINE; if (!w || !w->points) break;
        put(&B, "W\t"); layer(&B, o); put(&B, "\t%d\t%u", (w->flag & 512) ? 1 : 0, (unsigned)w->num_points);
        for (BITCODE_BL k = 0; k < w->num_points; k++) put(&B, "\t%.6f\t%.6f", w->points[k].x, w->points[k].y);
        put(&B, "\n"); break; }
      case DWG_TYPE_TEXT: { Dwg_Entity_TEXT *t = o->tio.entity->tio.TEXT; if (!t || !t->text_value) break;
        put(&B, "T\t"); layer(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x, t->ins_pt.y, t->height); txt(&B, (const char *)t->text_value); put(&B, "\n"); break; }
      case DWG_TYPE_ATTRIB: { Dwg_Entity_ATTRIB *t = o->tio.entity->tio.ATTRIB; if (!t || !t->text_value) break;
        put(&B, "T\t"); layer(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x, t->ins_pt.y, t->height); txt(&B, (const char *)t->text_value); put(&B, "\n"); break; }
      case DWG_TYPE_MTEXT: { Dwg_Entity_MTEXT *t = o->tio.entity->tio.MTEXT; if (!t || !t->text) break;
        put(&B, "T\t"); layer(&B, o); put(&B, "\t%.6f\t%.6f\t%.6f\t", t->ins_pt.x, t->ins_pt.y, t->text_height); txt(&B, (const char *)t->text); put(&B, "\n"); break; }
      case DWG_TYPE_ENDBLK: case DWG_TYPE_BLOCK: case DWG_TYPE_SEQEND: case DWG_TYPE_ATTDEF: case DWG_TYPE_VIEWPORT:
      case DWG_TYPE_VERTEX_2D: case DWG_TYPE_VERTEX_3D: case DWG_TYPE_VERTEX_MESH: case DWG_TYPE_VERTEX_PFACE: case DWG_TYPE_VERTEX_PFACE_FACE: break;
      default: skipped++; break;
    }
  }
  put(&B, "S\t%u\n", skipped);
  dwg_free(&dwg);
  return B.b;
}
