#include "jni_shared.hpp"

extern "C" { //For JNI support

static const int kMaxImageFormDepth = 16;
static const size_t kMaxImageRegions = 1024;
static const size_t kMaxPageItems = 20000;
static const float kClipTolerance = 0.01f;
static const double kMaxAlphaCheckPixels = 4000000.0;
static const float kTextCoverShare = 0.1f;

struct UserBox {
    float left;
    float bottom;
    float right;
    float top;
};

struct UserPoint {
    float x;
    float y;
};

struct ClipPolygon {
    std::vector<UserPoint> points;
    bool simple;
};

struct PageItem {
    bool image;
    UserBox box;
    float quad[8];
    FPDF_PAGEOBJECT object;
    FS_MATRIX matrix;
    bool topLevel;
};

static FS_MATRIX concatMatrix(const FS_MATRIX& inner, const FS_MATRIX& outer) {
    FS_MATRIX result;
    result.a = inner.a * outer.a + inner.b * outer.c;
    result.b = inner.a * outer.b + inner.b * outer.d;
    result.c = inner.c * outer.a + inner.d * outer.c;
    result.d = inner.c * outer.b + inner.d * outer.d;
    result.e = inner.e * outer.a + inner.f * outer.c + outer.e;
    result.f = inner.e * outer.b + inner.f * outer.d + outer.f;
    return result;
}

static void transformPoint(const FS_MATRIX& m, float x, float y, float* outX, float* outY) {
    *outX = m.a * x + m.c * y + m.e;
    *outY = m.b * x + m.d * y + m.f;
}

static bool intersectBox(UserBox* box, const UserBox& other) {
    box->left = std::max(box->left, other.left);
    box->bottom = std::max(box->bottom, other.bottom);
    box->right = std::min(box->right, other.right);
    box->top = std::min(box->top, other.top);
    return box->left < box->right && box->bottom < box->top;
}

static float boxArea(const UserBox& box) {
    if (!(box.right > box.left) || !(box.top > box.bottom)) {
        return 0;
    }
    return (box.right - box.left) * (box.top - box.bottom);
}

static UserBox pointsBox(const float* xy, int count) {
    UserBox box = {xy[0], xy[1], xy[0], xy[1]};
    for (int i = 1; i < count; i++) {
        box.left = std::min(box.left, xy[i * 2]);
        box.bottom = std::min(box.bottom, xy[i * 2 + 1]);
        box.right = std::max(box.right, xy[i * 2]);
        box.top = std::max(box.top, xy[i * 2 + 1]);
    }
    return box;
}

static void appendObjectClip(FPDF_PAGEOBJECT object, const FS_MATRIX& toPage, std::vector<ClipPolygon>& clips) {
    FPDF_CLIPPATH clip = FPDFPageObj_GetClipPath(object);
    if (clip == NULL) {
        return;
    }
    int pathCount = FPDFClipPath_CountPaths(clip);
    for (int p = 0; p < pathCount; p++) {
        int segmentCount = FPDFClipPath_CountPathSegments(clip, p);
        ClipPolygon polygon;
        polygon.simple = true;
        for (int s = 0; s < segmentCount; s++) {
            FPDF_PATHSEGMENT segment = FPDFClipPath_GetPathSegment(clip, p, s);
            float x;
            float y;
            if (segment == NULL || !FPDFPathSegment_GetPoint(segment, &x, &y)) {
                polygon.simple = false;
                continue;
            }
            int type = FPDFPathSegment_GetType(segment);
            if (type == FPDF_SEGMENT_BEZIERTO || type == FPDF_SEGMENT_UNKNOWN
                    || (type == FPDF_SEGMENT_MOVETO && s > 0)) {
                polygon.simple = false;
            }
            UserPoint point;
            transformPoint(toPage, x, y, &point.x, &point.y);
            polygon.points.push_back(point);
        }
        if (!polygon.points.empty()) {
            clips.push_back(polygon);
        }
    }
}

static std::vector<UserPoint> distinctCorners(const ClipPolygon& polygon) {
    std::vector<UserPoint> corners = polygon.points;
    if (corners.size() > 1) {
        const UserPoint& first = corners.front();
        const UserPoint& last = corners.back();
        if (fabsf(first.x - last.x) <= kClipTolerance && fabsf(first.y - last.y) <= kClipTolerance) {
            corners.pop_back();
        }
    }
    return corners;
}

static bool isAxisAlignedRect(const std::vector<UserPoint>& corners) {
    if (corners.size() != 4) {
        return false;
    }
    for (size_t i = 0; i < 4; i++) {
        const UserPoint& a = corners[i];
        const UserPoint& b = corners[(i + 1) % 4];
        if (fabsf(a.x - b.x) > kClipTolerance && fabsf(a.y - b.y) > kClipTolerance) {
            return false;
        }
    }
    return true;
}

static bool convexContains(const std::vector<UserPoint>& corners, const float* quad) {
    size_t n = corners.size();
    if (n < 3) {
        return false;
    }
    float sign = 0;
    for (size_t i = 0; i < n; i++) {
        const UserPoint& a = corners[i];
        const UserPoint& b = corners[(i + 1) % n];
        for (int c = 0; c < 4; c++) {
            float cross = (b.x - a.x) * (quad[c * 2 + 1] - a.y) - (b.y - a.y) * (quad[c * 2] - a.x);
            if (fabsf(cross) <= kClipTolerance) {
                continue;
            }
            if (sign == 0) {
                sign = cross > 0 ? 1 : -1;
            } else if ((cross > 0 ? 1 : -1) != sign) {
                return false;
            }
        }
    }
    return true;
}

static bool applyClips(const std::vector<ClipPolygon>& clips, const float* quad, UserBox* box) {
    for (const ClipPolygon& polygon : clips) {
        std::vector<UserPoint> corners = distinctCorners(polygon);
        std::vector<float> xy;
        for (const UserPoint& point : corners) {
            xy.push_back(point.x);
            xy.push_back(point.y);
        }
        if (xy.empty()) {
            continue;
        }
        if (polygon.simple && isAxisAlignedRect(corners)) {
            if (!intersectBox(box, pointsBox(xy.data(), (int)corners.size()))) {
                return false;
            }
            continue;
        }
        if (!polygon.simple || !convexContains(corners, quad)) {
            return false;
        }
    }
    return true;
}

static bool isColorImage(FPDF_PAGEOBJECT object, FPDF_PAGE page) {
    FPDF_IMAGEOBJ_METADATA metadata;
    if (!FPDFImageObj_GetImageMetadata(object, page, &metadata)) {
        return false;
    }
    return metadata.bits_per_pixel != 1;
}

static bool hasTransparentPixels(FPDF_DOCUMENT document, FPDF_PAGE page, FPDF_PAGEOBJECT object,
                                 const FS_MATRIX& matrix, const UserBox* visible) {
    if (fabsf(matrix.b) > kClipTolerance || fabsf(matrix.c) > kClipTolerance) {
        return false;
    }
    double width = ceil(fabs((double)matrix.a));
    double height = ceil(fabs((double)matrix.d));
    if (width < 4 || height < 4 || width * height > kMaxAlphaCheckPixels) {
        return false;
    }
    FPDF_BITMAP bitmap = FPDFImageObj_GetRenderedBitmap(document, page, object);
    if (bitmap == NULL) {
        return false;
    }
    bool transparent = false;
    int bitmapWidth = FPDFBitmap_GetWidth(bitmap);
    int bitmapHeight = FPDFBitmap_GetHeight(bitmap);
    int stride = FPDFBitmap_GetStride(bitmap);
    const unsigned char* buffer = static_cast<const unsigned char*>(FPDFBitmap_GetBuffer(bitmap));
    if (FPDFBitmap_GetFormat(bitmap) == FPDFBitmap_BGRA && buffer != NULL
            && bitmapWidth > 2 && bitmapHeight > 2) {
        float minX = matrix.e + std::min(matrix.a, 0.0f);
        float minY = matrix.f + std::min(matrix.d, 0.0f);
        long total = 0;
        long clear = 0;
        for (int y = 1; y < bitmapHeight - 1; y++) {
            const unsigned char* row = buffer + (size_t)y * stride;
            float pageY = minY + (bitmapHeight - y - 0.5f);
            for (int x = 1; x < bitmapWidth - 1; x++) {
                float pageX = minX + x + 0.5f;
                if (visible != NULL && (pageX < visible->left + 1 || pageX > visible->right - 1
                        || pageY < visible->bottom + 1 || pageY > visible->top - 1)) {
                    continue;
                }
                total++;
                if (row[x * 4 + 3] < 128) {
                    clear++;
                }
            }
        }
        transparent = total > 0 && clear * 100 > total;
    }
    FPDFBitmap_Destroy(bitmap);
    return transparent;
}

static void collectPageItems(FPDF_PAGE page, FPDF_PAGEOBJECT form, const FS_MATRIX& toPage,
                             const std::vector<ClipPolygon>& inheritedClips, bool insideTransparency,
                             int depth, std::vector<PageItem>& items, size_t* imageCount) {
    int count = form == NULL ? FPDFPage_CountObjects(page) : FPDFFormObj_CountObjects(form);
    for (int i = 0; i < count; i++) {
        if (items.size() >= kMaxPageItems || *imageCount >= kMaxImageRegions) {
            return;
        }
        FPDF_PAGEOBJECT object = form == NULL ? FPDFPage_GetObject(page, i)
                                              : FPDFFormObj_GetObject(form, (unsigned long)i);
        if (object == NULL) {
            continue;
        }
        int type = FPDFPageObj_GetType(object);
        if (type != FPDF_PAGEOBJ_IMAGE && type != FPDF_PAGEOBJ_FORM && type != FPDF_PAGEOBJ_TEXT) {
            continue;
        }
        if (type == FPDF_PAGEOBJ_TEXT) {
            float left;
            float bottom;
            float right;
            float top;
            if (!FPDFPageObj_GetBounds(object, &left, &bottom, &right, &top)) {
                continue;
            }
            PageItem item = {};
            item.image = false;
            float corners[8] = {left, bottom, right, bottom, right, top, left, top};
            for (int c = 0; c < 4; c++) {
                transformPoint(toPage, corners[c * 2], corners[c * 2 + 1], &item.quad[c * 2], &item.quad[c * 2 + 1]);
            }
            item.box = pointsBox(item.quad, 4);
            items.push_back(item);
            continue;
        }
        FS_MATRIX matrix;
        if (!FPDFPageObj_GetMatrix(object, &matrix)) {
            continue;
        }
        std::vector<ClipPolygon> clips = inheritedClips;
        appendObjectClip(object, toPage, clips);
        FS_MATRIX objectToPage = concatMatrix(matrix, toPage);
        bool transparent = insideTransparency || FPDFPageObj_HasTransparency(object);
        if (type == FPDF_PAGEOBJ_FORM) {
            if (depth < kMaxImageFormDepth) {
                collectPageItems(page, object, objectToPage, clips, transparent, depth + 1, items, imageCount);
            }
            continue;
        }
        if (transparent || !isColorImage(object, page)) {
            continue;
        }
        PageItem item = {};
        item.image = true;
        item.object = object;
        item.matrix = matrix;
        item.topLevel = depth == 0;
        static const float unitCorners[4][2] = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int c = 0; c < 4; c++) {
            transformPoint(objectToPage, unitCorners[c][0], unitCorners[c][1], &item.quad[c * 2], &item.quad[c * 2 + 1]);
        }
        item.box = pointsBox(item.quad, 4);
        if (!applyClips(clips, item.quad, &item.box)) {
            continue;
        }
        items.push_back(item);
        (*imageCount)++;
    }
}

static bool coveredByLaterText(const std::vector<PageItem>& items, size_t imageIndex) {
    const UserBox& image = items[imageIndex].box;
    float limit = boxArea(image) * kTextCoverShare;
    if (limit <= 0) {
        return false;
    }
    float covered = 0;
    for (size_t j = imageIndex + 1; j < items.size(); j++) {
        if (items[j].image) {
            continue;
        }
        UserBox overlap = items[j].box;
        if (!intersectBox(&overlap, image)) {
            continue;
        }
        covered += boxArea(overlap);
        if (covered >= limit) {
            return true;
        }
    }
    return false;
}

JNI_FUNC(jfloatArray, PdfiumCore, nativeGetPageImageRegions)(JNI_ARGS, jlong docPtr, jlong pagePtr) {
    DocumentFile *doc = reinterpret_cast<DocumentFile*>(docPtr);
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    if (doc == NULL || page == NULL) {
        return env->NewFloatArray(0);
    }
    std::vector<PageItem> items;
    size_t imageCount = 0;
    FS_MATRIX identity = {1, 0, 0, 1, 0, 0};
    std::vector<ClipPolygon> noClips;
    collectPageItems(page, NULL, identity, noClips, false, 0, items, &imageCount);
    std::vector<jfloat> values;
    for (size_t i = 0; i < items.size(); i++) {
        const PageItem& item = items[i];
        if (!item.image || coveredByLaterText(items, i)
                || hasTransparentPixels(doc->pdfDocument, page, item.object, item.matrix,
                                        item.topLevel ? &item.box : NULL)) {
            continue;
        }
        values.insert(values.end(), item.quad, item.quad + 8);
        values.push_back(item.box.left);
        values.push_back(item.box.bottom);
        values.push_back(item.box.right);
        values.push_back(item.box.top);
    }
    jfloatArray result = env->NewFloatArray(values.size());
    if (result != NULL && !values.empty()) {
        env->SetFloatArrayRegion(result, 0, values.size(), values.data());
    }
    return result;
}

}//extern C
