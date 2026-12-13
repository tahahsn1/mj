#include "jni_shared.hpp"

static bool setAnnotWideValue(FPDF_ANNOTATION annot, const char* key, const std::vector<FPDF_WCHAR>& value) {
    std::vector<FPDF_WCHAR> terminated(value);
    terminated.push_back(0);
    return FPDFAnnot_SetStringValue(annot, key, terminated.data());
}

static bool isPdfTokenDelimiter(char value) {
    return value == ' ' || value == '\n' || value == '\r' || value == '\t'
            || value == '[' || value == ']' || value == '(' || value == ')'
            || value == '<' || value == '>' || value == '{' || value == '}';
}

static bool parseDoubleToken(const std::string& token, double* value) {
    if (token.empty()) {
        return false;
    }
    char* end = NULL;
    double parsed = strtod(token.c_str(), &end);
    if (end == token.c_str() || *end != '\0') {
        return false;
    }
    *value = parsed;
    return true;
}

static unsigned int colorComponentToByte(double component) {
    double scaled = component <= 1.0 ? component * 255.0 : component;
    if (scaled < 0.0) {
        scaled = 0.0;
    }
    if (scaled > 255.0) {
        scaled = 255.0;
    }
    return static_cast<unsigned int>(round(scaled));
}

static bool setColorFromRecentNumbers(const std::vector<double>& recentNumbers,
                                      unsigned int* red,
                                      unsigned int* green,
                                      unsigned int* blue,
                                      unsigned int* alpha) {
    if (recentNumbers.size() < 3) {
        return false;
    }
    size_t start = recentNumbers.size() - 3;
    *red = colorComponentToByte(recentNumbers[start]);
    *green = colorComponentToByte(recentNumbers[start + 1]);
    *blue = colorComponentToByte(recentNumbers[start + 2]);
    *alpha = 255;
    return true;
}

static bool updateColorFromAppearanceToken(const std::string& token,
                                           const std::vector<double>& recentNumbers,
                                           unsigned int* red,
                                           unsigned int* green,
                                           unsigned int* blue,
                                           unsigned int* alpha) {
    if (token == "rg" || token == "RG" || token == "sc" || token == "SC"
            || token == "scn" || token == "SCN") {
        return setColorFromRecentNumbers(recentNumbers, red, green, blue, alpha);
    }
    if ((token == "g" || token == "G") && !recentNumbers.empty()) {
        unsigned int gray = colorComponentToByte(recentNumbers.back());
        *red = gray;
        *green = gray;
        *blue = gray;
        *alpha = 255;
        return true;
    }
    if ((token == "k" || token == "K") && recentNumbers.size() >= 4) {
        size_t start = recentNumbers.size() - 4;
        double cyan = recentNumbers[start];
        double magenta = recentNumbers[start + 1];
        double yellow = recentNumbers[start + 2];
        double black = recentNumbers[start + 3];
        *red = colorComponentToByte(1.0 - fmin(1.0, cyan + black));
        *green = colorComponentToByte(1.0 - fmin(1.0, magenta + black));
        *blue = colorComponentToByte(1.0 - fmin(1.0, yellow + black));
        *alpha = 255;
        return true;
    }
    return false;
}

static bool getAnnotAppearanceStreamColor(FPDF_ANNOTATION annot,
                                          unsigned int* red,
                                          unsigned int* green,
                                          unsigned int* blue,
                                          unsigned int* alpha) {
    unsigned long bytes = FPDFAnnot_GetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL, NULL, 0);
    if (bytes <= sizeof(FPDF_WCHAR)) {
        return false;
    }

    unsigned long bufferBytes = bytes + sizeof(FPDF_WCHAR);
    std::vector<FPDF_WCHAR> wide(bufferBytes / sizeof(FPDF_WCHAR));
    unsigned long copied = FPDFAnnot_GetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL,
                                           wide.data(), bufferBytes);
    if (copied == 0 || copied > bufferBytes) {
        return false;
    }

    std::vector<double> recentNumbers;
    std::string token;
    bool foundColor = false;
    size_t length = copied / sizeof(FPDF_WCHAR);
    for (size_t i = 0; i <= length; i++) {
        char value = '\0';
        if (i < length && wide[i] != 0 && wide[i] <= 0x7F) {
            value = static_cast<char>(wide[i]);
        }
        if (i == length || value == '\0' || isPdfTokenDelimiter(value)) {
            if (!token.empty()) {
                double number;
                if (parseDoubleToken(token, &number)) {
                    recentNumbers.push_back(number);
                    if (recentNumbers.size() > 8) {
                        recentNumbers.erase(recentNumbers.begin());
                    }
                } else if (updateColorFromAppearanceToken(token, recentNumbers,
                                                          red, green, blue, alpha)) {
                    foundColor = true;
                    recentNumbers.clear();
                } else {
                    recentNumbers.clear();
                }
                token.clear();
            }
        } else {
            token.push_back(value);
        }
    }
    return foundColor;
}

static bool getAnnotAppearanceColor(FPDF_ANNOTATION annot,
                                    unsigned int* red,
                                    unsigned int* green,
                                    unsigned int* blue,
                                    unsigned int* alpha) {
    int objectCount = FPDFAnnot_GetObjectCount(annot);
    for (int i = 0; i < objectCount; i++) {
        FPDF_PAGEOBJECT object = FPDFAnnot_GetObject(annot, i);
        if (object == NULL) {
            continue;
        }
        unsigned int objectRed;
        unsigned int objectGreen;
        unsigned int objectBlue;
        unsigned int objectAlpha;
        if (FPDFPageObj_GetFillColor(object, &objectRed, &objectGreen, &objectBlue, &objectAlpha)
                && objectAlpha > 0) {
            *red = objectRed;
            *green = objectGreen;
            *blue = objectBlue;
            *alpha = objectAlpha;
            return true;
        }
        if (FPDFPageObj_GetStrokeColor(object, &objectRed, &objectGreen, &objectBlue, &objectAlpha)
                && objectAlpha > 0) {
            *red = objectRed;
            *green = objectGreen;
            *blue = objectBlue;
            *alpha = objectAlpha;
            return true;
        }
    }
    return getAnnotAppearanceStreamColor(annot, red, green, blue, alpha);
}

static const float UNDERLINE_INK_DEEPEN = 1.4f;
static const float UNDERLINE_INK_SHADE = 0.9f;

static unsigned int underlineInkChannel(int value) {
    int scaled = static_cast<int>((255 - value) * UNDERLINE_INK_DEEPEN);
    int deep = 255 - (scaled < 255 ? scaled : 255);
    return static_cast<unsigned int>(static_cast<int>(deep * UNDERLINE_INK_SHADE));
}

static bool getHighlightAnnotationColor(FPDF_ANNOTATION annot,
                                        unsigned int* red,
                                        unsigned int* green,
                                        unsigned int* blue,
                                        unsigned int* alpha) {
    if (getAnnotStoredColor(annot, red, green, blue)) {
        *alpha = 255;
        return true;
    }
    bool found = getAnnotAppearanceColor(annot, red, green, blue, alpha)
            || FPDFAnnot_GetColor(annot, FPDFANNOT_COLORTYPE_Color, red, green, blue, alpha);
    if (!found || FPDFAnnot_GetSubtype(annot) != FPDF_ANNOT_UNDERLINE || !isAppHighlightAnnotation(annot)) {
        return found;
    }
    unsigned int* channels[3] = {red, green, blue};
    unsigned int palette[3];
    bool undone = true;
    for (int i = 0; i < 3 && undone; i++) {
        undone = false;
        for (int value = 255; value >= 0; value--) {
            if (underlineInkChannel(value) == *channels[i]) {
                palette[i] = static_cast<unsigned int>(value);
                undone = true;
                break;
            }
        }
    }
    if (undone) {
        *red = palette[0];
        *green = palette[1];
        *blue = palette[2];
        *alpha = 255;
    }
    return true;
}

static bool isEditableHighlightAnnotation(FPDF_ANNOTATION annot, const std::vector<FPDF_WCHAR>& group) {
    if (group.empty()) {
        return annot != NULL
                && FPDFAnnot_GetSubtype(annot) == FPDF_ANNOT_HIGHLIGHT
                && getAnnotWideString(annot, "MJSearch").empty();
    }
    return isAppHighlightAnnotation(annot) && wideEquals(getAnnotWideString(annot, "MJGroup"), group);
}

static bool isQuoteWhitespace(FPDF_WCHAR value) {
    return value == 0x20 || value == 0x0A || value == 0x0D || value == 0x09;
}

static double triangleSide(double ax, double ay, double bx, double by, double px, double py) {
    return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
}

static bool isInsideTriangle(double ax, double ay, double bx, double by, double cx, double cy,
                             double px, double py) {
    if (triangleSide(ax, ay, bx, by, cx, cy) == 0) {
        return false;
    }
    double first = triangleSide(ax, ay, bx, by, px, py);
    double second = triangleSide(bx, by, cx, cy, px, py);
    double third = triangleSide(cx, cy, ax, ay, px, py);
    bool hasNegative = first < 0 || second < 0 || third < 0;
    bool hasPositive = first > 0 || second > 0 || third > 0;
    return !(hasNegative && hasPositive);
}

static bool isInsideQuad(const FS_QUADPOINTSF& quad, double px, double py) {
    return isInsideTriangle(quad.x1, quad.y1, quad.x2, quad.y2, quad.x3, quad.y3, px, py)
            || isInsideTriangle(quad.x1, quad.y1, quad.x2, quad.y2, quad.x4, quad.y4, px, py)
            || isInsideTriangle(quad.x1, quad.y1, quad.x3, quad.y3, quad.x4, quad.y4, px, py)
            || isInsideTriangle(quad.x2, quad.y2, quad.x3, quad.y3, quad.x4, quad.y4, px, py);
}

static const int QUOTE_MAX_PAGE_CHARS = 200000;
static const size_t QUOTE_MAX_QUADS = 1024;
static const long long QUOTE_PAGE_BUDGET = 5000000;

struct QuotePageText {
    FPDF_TEXTPAGE textPage = NULL;
    bool loaded = false;
    std::vector<double> centers;
    std::vector<bool> hasCenter;
    long long budget = QUOTE_PAGE_BUDGET;
};

static void loadQuotePageText(FPDF_PAGE page, QuotePageText& text) {
    if (text.loaded) {
        return;
    }
    text.loaded = true;
    text.textPage = FPDFText_LoadPage(page);
    if (text.textPage == NULL) {
        return;
    }
    int charCount = FPDFText_CountChars(text.textPage);
    if (charCount <= 0 || charCount > QUOTE_MAX_PAGE_CHARS) {
        return;
    }
    text.centers.resize(static_cast<size_t>(charCount) * 2, 0.0);
    text.hasCenter.resize(charCount, false);
    for (int i = 0; i < charCount; i++) {
        double left;
        double right;
        double bottom;
        double top;
        if (FPDFText_GetCharBox(text.textPage, i, &left, &right, &bottom, &top)) {
            text.centers[static_cast<size_t>(i) * 2] = (left + right) / 2.0;
            text.centers[static_cast<size_t>(i) * 2 + 1] = (bottom + top) / 2.0;
            text.hasCenter[i] = true;
        }
    }
}

static std::vector<FPDF_WCHAR> quoteUnderAnnotation(FPDF_ANNOTATION annot,
                                                    QuotePageText& text,
                                                    const FS_RECTF& bounds) {
    std::vector<FPDF_WCHAR> quote;
    FPDF_TEXTPAGE textPage = text.textPage;
    int charCount = static_cast<int>(text.hasCenter.size());
    if (textPage == NULL || charCount <= 0) {
        return quote;
    }

    std::vector<FS_QUADPOINTSF> quads;
    size_t quadCount = FPDFAnnot_CountAttachmentPoints(annot);
    if (quadCount > QUOTE_MAX_QUADS) {
        return quote;
    }
    for (size_t q = 0; q < quadCount; q++) {
        FS_QUADPOINTSF quad;
        if (!FPDFAnnot_GetAttachmentPoints(annot, q, &quad)) {
            continue;
        }
        quads.push_back(quad);
    }
    if (quads.empty()) {
        FS_QUADPOINTSF quad;
        quad.x1 = bounds.left;
        quad.y1 = bounds.top;
        quad.x2 = bounds.right;
        quad.y2 = bounds.top;
        quad.x3 = bounds.left;
        quad.y3 = bounds.bottom;
        quad.x4 = bounds.right;
        quad.y4 = bounds.bottom;
        quads.push_back(quad);
    }

    long long cost = static_cast<long long>(charCount) * static_cast<long long>(quads.size());
    if (cost > text.budget) {
        return quote;
    }
    text.budget -= cost;

    std::vector<int> runs;
    int runStart = -1;
    int runLength = 0;
    int i = 0;
    while (i <= charCount) {
        bool keep = false;
        if (i < charCount && text.hasCenter[i]) {
            double cx = text.centers[static_cast<size_t>(i) * 2];
            double cy = text.centers[static_cast<size_t>(i) * 2 + 1];
            for (size_t q = 0; q < quads.size() && !keep; q++) {
                keep = isInsideQuad(quads[q], cx, cy);
            }
        }
        if (keep) {
            if (runStart < 0) {
                runStart = i;
            }
            runLength++;
        } else if (runStart >= 0) {
            runs.push_back(runStart);
            runs.push_back(runLength);
            runStart = -1;
            runLength = 0;
        }
        i++;
    }

    std::vector<FPDF_WCHAR> joined;
    for (size_t r = 0; r + 1 < runs.size(); r += 2) {
        int start = runs[r];
        int length = runs[r + 1];
        std::vector<unsigned short> buffer(length + 1, 0);
        int written = FPDFText_GetText(textPage, start, length, buffer.data());
        if (written <= 0) {
            continue;
        }
        int usable = written - 1;
        if (usable > length) {
            usable = length;
        }
        if (!joined.empty()) {
            joined.push_back(0x20);
        }
        for (int k = 0; k < usable; k++) {
            joined.push_back(static_cast<FPDF_WCHAR>(buffer[k]));
        }
    }

    size_t begin = 0;
    size_t end = joined.size();
    while (begin < end && isQuoteWhitespace(joined[begin])) {
        begin++;
    }
    while (end > begin && isQuoteWhitespace(joined[end - 1])) {
        end--;
    }
    return std::vector<FPDF_WCHAR>(joined.begin() + begin, joined.begin() + end);
}

extern "C" { //For JNI support

JNI_FUNC(jboolean, PdfiumCore, nativeCreateHighlightAnnotation)(JNI_ARGS,
    jlong docPtr,
    jlong pagePtr,
    jint pageIndex,
    jobjectArray rects,
    jint red,
    jint green,
    jint blue,
    jint alpha,
    jboolean underline,
    jint inkRed,
    jint inkGreen,
    jint inkBlue,
    jstring contents,
    jstring groupKey,
    jstring creationDate,
    jstring author
) {
    DocumentFile *doc = reinterpret_cast<DocumentFile*>(docPtr);
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    (void) alpha;
    if (doc == NULL || page == NULL || rects == NULL) {
        return false;
    }
    FPDF_ANNOTATION_SUBTYPE subtype = underline ? FPDF_ANNOT_UNDERLINE : FPDF_ANNOT_HIGHLIGHT;
    if (!FPDFAnnot_IsSupportedSubtype(subtype)) {
        return false;
    }
    unsigned int strokeRed = underline ? inkRed : red;
    unsigned int strokeGreen = underline ? inkGreen : green;
    unsigned int strokeBlue = underline ? inkBlue : blue;

    jsize rectCount = env->GetArrayLength(rects);
    if (rectCount <= 0) {
        return false;
    }

    bool success = true;
    bool createdAny = false;
    std::vector<int> createdIndexes;
    std::string groupName = jstringToUtf8(env, groupKey);
    if (groupName.empty()) {
        groupName = makeAnnotName();
    }

    for (jsize i = 0; i < rectCount; i++) {
        jfloatArray rectArray = static_cast<jfloatArray>(env->GetObjectArrayElement(rects, i));
        if (rectArray == NULL) {
            success = false;
            break;
        }
        if (env->GetArrayLength(rectArray) < 4) {
            env->DeleteLocalRef(rectArray);
            success = false;
            break;
        }

        jfloat values[4];
        env->GetFloatArrayRegion(rectArray, 0, 4, values);
        env->DeleteLocalRef(rectArray);
        if (env->ExceptionCheck()) {
            success = false;
            break;
        }

        FS_RECTF rect;
        rect.left = fmin(values[0], values[2]);
        rect.right = fmax(values[0], values[2]);
        rect.top = fmax(values[1], values[3]);
        rect.bottom = fmin(values[1], values[3]);
        if (rect.right <= rect.left || rect.top <= rect.bottom) {
            continue;
        }

        FPDF_ANNOTATION annot = FPDFPage_CreateAnnot(page, subtype);
        if (annot == NULL) {
            success = false;
            break;
        }

        FS_QUADPOINTSF quadpoints;
        quadpoints.x1 = rect.left;
        quadpoints.y1 = rect.top;
        quadpoints.x2 = rect.right;
        quadpoints.y2 = rect.top;
        quadpoints.x3 = rect.left;
        quadpoints.y3 = rect.bottom;
        quadpoints.x4 = rect.right;
        quadpoints.y4 = rect.bottom;
        std::string name = makeAnnotName();
        std::string colorValue = colorToHex(red, green, blue);
        bool annotSuccess = FPDFAnnot_SetRect(annot, &rect)
                && FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, strokeRed, strokeGreen, strokeBlue, 255)
                && FPDFAnnot_AppendAttachmentPoints(annot, &quadpoints)
                && FPDFAnnot_SetFlags(annot, FPDF_ANNOT_FLAG_PRINT | FPDF_ANNOT_FLAG_HIDDEN)
                && setAnnotWideString(env, annot, "MJQuote", contents)
                && setAnnotWideString(env, annot, "T", author)
                && setAnnotAsciiString(annot, "NM", name.c_str())
                && setAnnotAsciiString(annot, "MJGroup", groupName.c_str())
                && setAnnotAsciiString(annot, "MJColor", colorValue.c_str())
                && setAnnotWideString(env, annot, "CreationDate", creationDate);
        int annotIndex = FPDFPage_GetAnnotIndex(page, annot);
        FPDFPage_CloseAnnot(annot);
        if (!annotSuccess) {
            if (annotIndex >= 0) {
                FPDFPage_RemoveAnnot(page, annotIndex);
            }
            success = false;
            break;
        }
        if (annotIndex >= 0) {
            createdIndexes.push_back(annotIndex);
        }
        createdAny = true;
    }

    if (!createdAny) {
        success = false;
    }
    if (!success) {
        for (std::vector<int>::reverse_iterator it = createdIndexes.rbegin(); it != createdIndexes.rend(); ++it) {
            FPDFPage_RemoveAnnot(page, *it);
        }
    } else {
        doc->pagesWithAppHighlights.insert(page);
    }

    return success;
}

JNI_FUNC(jboolean, PdfiumCore, nativeAddSignatureContent)(JNI_ARGS,
    jlong docPtr,
    jlong pagePtr,
    jobjectArray strokes,
    jint red,
    jint green,
    jint blue,
    jfloat strokeWidth
) {
    DocumentFile *doc = reinterpret_cast<DocumentFile*>(docPtr);
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    if (doc == NULL || page == NULL || strokes == NULL || strokeWidth <= 0) {
        return false;
    }

    jsize strokeCount = env->GetArrayLength(strokes);
    if (strokeCount <= 0) {
        return false;
    }

    bool success = true;
    std::vector<FPDF_PAGEOBJECT> insertedPaths;

    for (jsize i = 0; i < strokeCount; i++) {
        jfloatArray strokeArray = static_cast<jfloatArray>(env->GetObjectArrayElement(strokes, i));
        if (strokeArray == NULL) {
            success = false;
            break;
        }
        jsize length = env->GetArrayLength(strokeArray);
        if (length < 2 || (length - 2) % 6 != 0) {
            env->DeleteLocalRef(strokeArray);
            success = false;
            break;
        }
        std::vector<jfloat> values(length);
        env->GetFloatArrayRegion(strokeArray, 0, length, values.data());
        env->DeleteLocalRef(strokeArray);
        if (env->ExceptionCheck()) {
            success = false;
            break;
        }

        FPDF_PAGEOBJECT path = FPDFPageObj_CreateNewPath(values[0], values[1]);
        if (path == NULL) {
            success = false;
            break;
        }
        bool pathSuccess = true;
        for (jsize k = 2; k + 5 < length; k += 6) {
            if (!FPDFPath_BezierTo(path, values[k], values[k + 1], values[k + 2],
                                   values[k + 3], values[k + 4], values[k + 5])) {
                pathSuccess = false;
                break;
            }
        }
        pathSuccess = pathSuccess
                && FPDFPath_SetDrawMode(path, 0, true)
                && FPDFPageObj_SetStrokeColor(path, red, green, blue, 255)
                && FPDFPageObj_SetStrokeWidth(path, strokeWidth)
                && FPDFPageObj_SetLineCap(path, FPDF_LINECAP_ROUND)
                && FPDFPageObj_SetLineJoin(path, FPDF_LINEJOIN_ROUND);
        if (!pathSuccess) {
            FPDFPageObj_Destroy(path);
            success = false;
            break;
        }
        FPDFPage_InsertObject(page, path);
        insertedPaths.push_back(path);
    }

    if (success) {
        success = FPDFPage_GenerateContent(page);
    }
    if (!success && !insertedPaths.empty()) {
        for (std::vector<FPDF_PAGEOBJECT>::reverse_iterator it = insertedPaths.rbegin();
             it != insertedPaths.rend(); ++it) {
            if (FPDFPage_RemoveObject(page, *it)) {
                FPDFPageObj_Destroy(*it);
            }
        }
        FPDFPage_GenerateContent(page);
    }
    return success;
}

JNI_FUNC(jobjectArray, PdfiumCore, nativeGetHighlightAnnotations)(JNI_ARGS,
    jlong pagePtr
) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    jclass hitClass = env->FindClass("com/shockwave/pdfium/PdfDocument$HighlightAnnotation");
    if (hitClass == NULL) {
        return NULL;
    }
    if (page == NULL) {
        return env->NewObjectArray(0, hitClass, NULL);
    }

    jclass rectClass = env->FindClass("android/graphics/RectF");
    if (rectClass == NULL) {
        env->DeleteLocalRef(hitClass);
        return NULL;
    }
    jmethodID rectConstructor = env->GetMethodID(rectClass, "<init>", "(FFFF)V");
    jmethodID hitConstructor = env->GetMethodID(hitClass, "<init>",
            "(ILjava/lang/String;Landroid/graphics/RectF;Ljava/lang/String;IZZLjava/lang/String;Ljava/lang/String;Z)V");
    if (rectConstructor == NULL || hitConstructor == NULL) {
        env->DeleteLocalRef(rectClass);
        env->DeleteLocalRef(hitClass);
        return NULL;
    }

    std::vector<jobject> annotations;
    QuotePageText quoteText;
    int annotCount = FPDFPage_GetAnnotCount(page);
    for (int i = 0; i < annotCount; i++) {
        FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, i);
        if (annot == NULL) {
            continue;
        }
        FPDF_ANNOTATION_SUBTYPE subtype = FPDFAnnot_GetSubtype(annot);
        if (!isListedHighlightAnnotation(annot)) {
            FPDFPage_CloseAnnot(annot);
            continue;
        }

        FS_RECTF rect;
        if (!FPDFAnnot_GetRect(annot, &rect)) {
            FPDFPage_CloseAnnot(annot);
            continue;
        }
        FS_RECTF bounds = normalizedRect(rect);
        jobject rectObject = env->NewObject(rectClass, rectConstructor,
                static_cast<jfloat>(bounds.left),
                static_cast<jfloat>(bounds.top),
                static_cast<jfloat>(bounds.right),
                static_cast<jfloat>(bounds.bottom));
        if (rectObject == NULL) {
            FPDFPage_CloseAnnot(annot);
            continue;
        }

        unsigned int red = 255;
        unsigned int green = 255;
        unsigned int blue = 0;
        unsigned int alpha = 255;
        getHighlightAnnotationColor(annot, &red, &green, &blue, &alpha);
        int color = 0xFF000000
                | ((red & 0xFF) << 16)
                | ((green & 0xFF) << 8)
                | (blue & 0xFF);
        jstring groupString = wideToJString(env, getAnnotWideString(annot, "MJGroup"));
        std::vector<FPDF_WCHAR> quote = getAnnotWideString(annot, "MJQuote");
        if (quote.empty() && !isAppHighlightAnnotation(annot)) {
            loadQuotePageText(page, quoteText);
            quote = quoteUnderAnnotation(annot, quoteText, bounds);
        }
        jstring contentsString = wideToJString(env, quote);
        jstring noteString = wideToJString(env, getAnnotWideString(annot, "Contents"));
        jstring createdString = wideToJString(env, getAnnotWideString(annot, "CreationDate"));
        jboolean appOwned = isAppHighlightAnnotation(annot);
        jboolean searchResult = !getAnnotWideString(annot, "MJSearch").empty();
        jboolean underline = subtype == FPDF_ANNOT_UNDERLINE;
        jobject hitObject = env->NewObject(hitClass, hitConstructor,
                static_cast<jint>(i), groupString, rectObject, contentsString, static_cast<jint>(color), appOwned,
                searchResult, noteString, createdString, underline);
        if (hitObject != NULL) {
            annotations.push_back(env->NewGlobalRef(hitObject));
            env->DeleteLocalRef(hitObject);
        }
        if (groupString != NULL) {
            env->DeleteLocalRef(groupString);
        }
        if (contentsString != NULL) {
            env->DeleteLocalRef(contentsString);
        }
        if (noteString != NULL) {
            env->DeleteLocalRef(noteString);
        }
        if (createdString != NULL) {
            env->DeleteLocalRef(createdString);
        }
        env->DeleteLocalRef(rectObject);
        FPDFPage_CloseAnnot(annot);
    }

    jobjectArray result = env->NewObjectArray(annotations.size(), hitClass, NULL);
    for (jsize i = 0; i < static_cast<jsize>(annotations.size()); i++) {
        env->SetObjectArrayElement(result, i, annotations[i]);
        env->DeleteGlobalRef(annotations[i]);
    }
    if (quoteText.textPage != NULL) {
        FPDFText_ClosePage(quoteText.textPage);
    }
    env->DeleteLocalRef(rectClass);
    env->DeleteLocalRef(hitClass);
    return result;
}

JNI_FUNC(jboolean, PdfiumCore, nativeSetHighlightAnnotationColor)(JNI_ARGS,
    jlong pagePtr,
    jint annotIndex,
    jstring groupKey,
    jint red,
    jint green,
    jint blue,
    jint inkRed,
    jint inkGreen,
    jint inkBlue
) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    if (page == NULL) {
        return false;
    }

    int annotCount = FPDFPage_GetAnnotCount(page);
    std::vector<FPDF_WCHAR> group = jstringToWide(env, groupKey);
    bool updatedAny = false;
    bool success = true;
    std::string colorValue = colorToHex(red, green, blue);

    for (int i = 0; i < annotCount; i++) {
        if (group.empty() && i != annotIndex) {
            continue;
        }
        FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, i);
        if (annot == NULL) {
            continue;
        }

        bool matches = isEditableHighlightAnnotation(annot, group);
        if (matches) {
            updatedAny = true;
            FPDFAnnot_SetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL, NULL);
            bool underline = FPDFAnnot_GetSubtype(annot) == FPDF_ANNOT_UNDERLINE;
            if (!FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color,
                                    underline ? inkRed : red,
                                    underline ? inkGreen : green,
                                    underline ? inkBlue : blue, 255)
                    || !setAnnotAsciiString(annot, "MJColor", colorValue.c_str())) {
                success = false;
            }
            FPDFAnnot_SetFlags(annot, FPDFAnnot_GetFlags(annot) | FPDF_ANNOT_FLAG_PRINT);
        }
        FPDFPage_CloseAnnot(annot);

        if (group.empty() && i == annotIndex) {
            break;
        }
    }

    return updatedAny && success;
}

JNI_FUNC(jboolean, PdfiumCore, nativeSetHighlightAnnotationNote)(JNI_ARGS,
    jlong pagePtr,
    jint annotIndex,
    jstring groupKey,
    jstring note,
    jstring modifiedDate
) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    if (page == NULL) {
        return false;
    }

    int annotCount = FPDFPage_GetAnnotCount(page);
    std::vector<FPDF_WCHAR> group = jstringToWide(env, groupKey);
    bool updatedAny = false;
    bool success = true;

    for (int i = 0; i < annotCount; i++) {
        if (group.empty() && i != annotIndex) {
            continue;
        }
        FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, i);
        if (annot == NULL) {
            continue;
        }

        bool matches = isEditableHighlightAnnotation(annot, group);
        if (matches) {
            updatedAny = true;
            if (!setAnnotWideString(env, annot, "Contents", note)
                    || !setAnnotWideString(env, annot, "M", modifiedDate)) {
                success = false;
            }
        }
        FPDFPage_CloseAnnot(annot);

        if (group.empty() && i == annotIndex) {
            break;
        }
    }

    return updatedAny && success;
}

JNI_FUNC(jboolean, PdfiumCore, nativeRemoveHighlightAnnotation)(JNI_ARGS,
    jlong pagePtr,
    jint annotIndex,
    jstring groupKey
) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    if (page == NULL) {
        return false;
    }

    int annotCount = FPDFPage_GetAnnotCount(page);
    std::vector<FPDF_WCHAR> group = jstringToWide(env, groupKey);
    bool removedAny = false;
    bool success = true;

    for (int i = annotCount - 1; i >= 0; i--) {
        if (group.empty() && i != annotIndex) {
            continue;
        }
        FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, i);
        if (annot == NULL) {
            continue;
        }
        bool matches = isEditableHighlightAnnotation(annot, group);
        int popupIndex = matches && group.empty() ? linkedPopupIndex(page, annot) : -1;
        FPDFPage_CloseAnnot(annot);
        if (matches) {
            removedAny = true;
            if (popupIndex > i && !FPDFPage_RemoveAnnot(page, popupIndex)) {
                success = false;
            }
            if (!FPDFPage_RemoveAnnot(page, i)) {
                success = false;
            }
            if (popupIndex >= 0 && popupIndex < i && !FPDFPage_RemoveAnnot(page, popupIndex)) {
                success = false;
            }
        }

        if (group.empty() && i == annotIndex) {
            break;
        }
    }

    return removedAny && success;
}

JNI_FUNC(jboolean, PdfiumCore, nativeSetHighlightAnnotationStyle)(JNI_ARGS,
    jlong docPtr,
    jlong pagePtr,
    jstring groupKey,
    jboolean underline,
    jint inkRed,
    jint inkGreen,
    jint inkBlue
) {
    DocumentFile *doc = reinterpret_cast<DocumentFile*>(docPtr);
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    std::vector<FPDF_WCHAR> group = jstringToWide(env, groupKey);
    if (doc == NULL || page == NULL || group.empty()) {
        return false;
    }
    FPDF_ANNOTATION_SUBTYPE target = underline ? FPDF_ANNOT_UNDERLINE : FPDF_ANNOT_HIGHLIGHT;
    if (!FPDFAnnot_IsSupportedSubtype(target)) {
        return false;
    }

    static const char* const copiedKeys[] = {
            "MJQuote", "T", "NM", "MJGroup", "CreationDate", "Contents", "M"
    };
    const size_t copiedKeyCount = sizeof(copiedKeys) / sizeof(copiedKeys[0]);

    bool matchedAny = false;
    bool success = true;
    std::vector<int> sourceIndexes;
    std::vector<int> createdIndexes;
    int annotCount = FPDFPage_GetAnnotCount(page);
    for (int i = 0; i < annotCount && success; i++) {
        FPDF_ANNOTATION source = FPDFPage_GetAnnot(page, i);
        if (source == NULL) {
            continue;
        }
        if (!isAppHighlightAnnotation(source) || !wideEquals(getAnnotWideString(source, "MJGroup"), group)) {
            FPDFPage_CloseAnnot(source);
            continue;
        }
        matchedAny = true;
        if (FPDFAnnot_GetSubtype(source) == target) {
            FPDFPage_CloseAnnot(source);
            continue;
        }

        FS_RECTF rect;
        unsigned int red = 255;
        unsigned int green = 255;
        unsigned int blue = 0;
        unsigned int alpha = 255;
        bool read = FPDFAnnot_GetRect(source, &rect)
                && getHighlightAnnotationColor(source, &red, &green, &blue, &alpha);
        std::vector<FS_QUADPOINTSF> quads;
        size_t quadCount = read ? FPDFAnnot_CountAttachmentPoints(source) : 0;
        for (size_t q = 0; q < quadCount && read; q++) {
            FS_QUADPOINTSF quad;
            if (!FPDFAnnot_GetAttachmentPoints(source, q, &quad)) {
                read = false;
            }
            quads.push_back(quad);
        }
        std::vector<std::vector<FPDF_WCHAR> > values;
        std::vector<bool> present;
        for (size_t k = 0; k < copiedKeyCount; k++) {
            present.push_back(FPDFAnnot_HasKey(source, copiedKeys[k]));
            values.push_back(getAnnotWideString(source, copiedKeys[k]));
        }
        int flags = FPDFAnnot_GetFlags(source);
        FPDFPage_CloseAnnot(source);
        if (!read || quads.empty()) {
            success = false;
            break;
        }

        FPDF_ANNOTATION created = FPDFPage_CreateAnnot(page, target);
        if (created == NULL) {
            success = false;
            break;
        }
        bool written = FPDFAnnot_SetRect(created, &rect)
                && FPDFAnnot_SetColor(created, FPDFANNOT_COLORTYPE_Color,
                                      underline ? inkRed : red,
                                      underline ? inkGreen : green,
                                      underline ? inkBlue : blue, 255)
                && FPDFAnnot_SetFlags(created, flags | FPDF_ANNOT_FLAG_PRINT | FPDF_ANNOT_FLAG_HIDDEN);
        for (size_t q = 0; q < quads.size() && written; q++) {
            written = FPDFAnnot_AppendAttachmentPoints(created, &quads[q]);
        }
        for (size_t k = 0; k < copiedKeyCount && written; k++) {
            if (present[k]) {
                written = setAnnotWideValue(created, copiedKeys[k], values[k]);
            }
        }
        written = written && setAnnotAsciiString(created, "MJColor", colorToHex(red, green, blue).c_str());
        int createdIndex = FPDFPage_GetAnnotIndex(page, created);
        FPDFPage_CloseAnnot(created);
        if (createdIndex >= 0) {
            createdIndexes.push_back(createdIndex);
        }
        if (!written || createdIndex < 0) {
            success = false;
            break;
        }
        sourceIndexes.push_back(i);
    }

    if (!success) {
        for (std::vector<int>::reverse_iterator it = createdIndexes.rbegin(); it != createdIndexes.rend(); ++it) {
            FPDFPage_RemoveAnnot(page, *it);
        }
        return false;
    }
    for (std::vector<int>::reverse_iterator it = sourceIndexes.rbegin(); it != sourceIndexes.rend(); ++it) {
        if (!FPDFPage_RemoveAnnot(page, *it)) {
            success = false;
        }
    }
    if (!createdIndexes.empty()) {
        doc->pagesWithAppHighlights.insert(page);
    }
    return matchedAny && success;
}

}//extern C
