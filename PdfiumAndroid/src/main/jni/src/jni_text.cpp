#include "jni_shared.hpp"

extern "C" { //For JNI support

JNI_FUNC(jboolean, PdfiumCore, nativeCreateAnnotInPage)(JNI_ARGS,
    jlong pagePtr,
    jint left,
    jint right,
    jint top,
    jint bottom,
    jint dpi,
    jboolean hasPadding
) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);

    if (page == NULL || !FPDFAnnot_IsSupportedSubtype(FPDF_ANNOT_HIGHLIGHT)) return false;
    FPDF_ANNOTATION annot = FPDFPage_CreateAnnot(page, FPDF_ANNOT_HIGHLIGHT);
    if (annot == NULL) return false;

    setAnnotAsciiString(annot, "MJSearch", "1");

    int red = 255, green = 0, blue = 0, alpha = 255;
    //FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_InteriorColor, red, green, blue, alpha);
    FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, red, green, blue, alpha);

    int padding = hasPadding ? 2 : 0;

    FS_RECTF rectF;
    rectF.left = left - padding;
    rectF.top = top + padding;
    rectF.right = right + padding;
    rectF.bottom = bottom - (padding + 1);   // increase it for bottom
    FPDFAnnot_SetRect(annot, &rectF);

    /*
       // FS_QUADPOINTSF
       leftTop 		p1
       rightTop	 	p2
       leftBottom	p3
       rightBottom	p4
    */
    FS_QUADPOINTSF quadpoints;

    quadpoints.x1 = rectF.left;
    quadpoints.y1 = rectF.top;

    quadpoints.x2 = rectF.right;
    quadpoints.y2 = rectF.top;

    quadpoints.x3 = rectF.left;
    quadpoints.y3 = rectF.bottom;

    quadpoints.x4 = rectF.right;
    quadpoints.y4 = rectF.bottom;

    FPDFAnnot_AppendAttachmentPoints(annot, & quadpoints);
    FPDFPage_CloseAnnot(annot);

    return true;
}

JNI_FUNC(jint, PdfiumCore, nativeClearSearchResultAnnot)(JNI_ARGS, jlong pagePtr, jint pageIndex) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    if (page == NULL) {
        return 0;
    }

    int removed = 0;
    int annotCount = FPDFPage_GetAnnotCount(page);
    for (int i = annotCount - 1; i >= 0; i--) {
        FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, i);
        if (annot == NULL) {
            continue;
        }
        bool isSearchAnnot = FPDFAnnot_GetSubtype(annot) == FPDF_ANNOT_HIGHLIGHT
                && !getAnnotWideString(annot, "MJSearch").empty();
        FPDFPage_CloseAnnot(annot);
        if (isSearchAnnot && FPDFPage_RemoveAnnot(page, i)) {
            removed++;
        }
    }

    return removed;
}

JNI_FUNC(jstring, PdfiumCore, nativeGetPageText)(JNI_ARGS, jlong pagePtr) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    FPDF_TEXTPAGE pageText = FPDFText_LoadPage(page);
    if (pageText == NULL) {
        return env->NewStringUTF("");
    }

    auto charCount = FPDFText_CountChars(pageText);
    if (charCount <= 0) {
        FPDFText_ClosePage(pageText);
        return env->NewStringUTF("");
    }
    jchar* str = (jchar*) malloc((charCount + 1) * sizeof(jchar));
    if (str == NULL) {
        FPDFText_ClosePage(pageText);
        return env->NewStringUTF("");
    }
    int length = FPDFText_GetText(pageText, 0, charCount, str);

    if (length > 0) {
        jstring result = env->NewString(str, length - 1);
        free(str);
        FPDFText_ClosePage(pageText);
        return result;
    }
    else {
        free(str);
        FPDFText_ClosePage(pageText);
        return env->NewStringUTF("");
    }
}

extern "C" FPDF_EXPORT size_t FPDF_CALLCONV
FPDFFont_GetFamilyName(FPDF_FONT font, char* buffer, size_t length);

JNI_FUNC(jobjectArray, PdfiumCore, nativeGetPageFonts)(JNI_ARGS, jlong pagePtr) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    jclass stringCls = env->FindClass("java/lang/String");
    if (page == NULL) {
        return env->NewObjectArray(0, stringCls, NULL);
    }

    std::set<std::string> entries;
    int objectCount = FPDFPage_CountObjects(page);
    for (int i = 0; i < objectCount; i++) {
        FPDF_PAGEOBJECT object = FPDFPage_GetObject(page, i);
        if (object == NULL || FPDFPageObj_GetType(object) != FPDF_PAGEOBJ_TEXT) {
            continue;
        }
        FPDF_FONT font = FPDFTextObj_GetFont(object);
        if (font == NULL) {
            continue;
        }
        size_t nameLength = FPDFFont_GetFamilyName(font, NULL, 0);
        if (nameLength == 0) {
            continue;
        }
        std::string name(nameLength, '\0');
        FPDFFont_GetFamilyName(font, &name[0], nameLength);
        while (!name.empty() && name[name.size() - 1] == '\0') {
            name.resize(name.size() - 1);
        }
        if (name.empty()) {
            continue;
        }
        int embedded = FPDFFont_GetIsEmbedded(font);
        entries.insert(name + "\t" + (embedded == 1 ? "1" : "0"));
    }

    jobjectArray result = env->NewObjectArray((jsize) entries.size(), stringCls, NULL);
    if (result == NULL) {
        return NULL;
    }
    jsize index = 0;
    for (std::set<std::string>::iterator it = entries.begin(); it != entries.end(); ++it) {
        jstring entry = env->NewStringUTF(it->c_str());
        env->SetObjectArrayElement(result, index++, entry);
        env->DeleteLocalRef(entry);
    }
    return result;
}

static jobjectArray textPageBounds(JNIEnv *env, jclass rectCls, FPDF_TEXTPAGE pageText, int start, int count) {
    int charStart = -1;
    for (int textIndex = start; textIndex < start + count && charStart < 0; ++textIndex) {
        charStart = FPDFText_GetCharIndexFromTextIndex(pageText, textIndex);
    }
    int charLast = -1;
    for (int textIndex = start + count - 1; textIndex >= start && charLast < 0; --textIndex) {
        charLast = FPDFText_GetCharIndexFromTextIndex(pageText, textIndex);
    }
    if (charStart < 0 || charLast < charStart) {
        return env->NewObjectArray(0, rectCls, 0);
    }

    int rectsCount = FPDFText_CountRects(pageText, charStart, charLast - charStart + 1);
    if (rectsCount < 0) {
        return env->NewObjectArray(0, rectCls, 0);
    }
    jmethodID constructorID = env->GetMethodID(rectCls, "<init>", "(IIII)V");
    jobjectArray array = env->NewObjectArray(rectsCount, rectCls, 0);
    if (array == NULL) {
        return NULL;
    }

    for (int i = 0; i < rectsCount; ++i) {
        double left = -1, top = -1, right = -1, bottom = -1;
        FPDFText_GetRect(pageText, i, &left, &top, &right, &bottom);
        jobject sizeObj = env->NewObject(
            rectCls, constructorID,
            (int) floor(left), (int) ceil(top), (int) floor(right), (int) ceil(bottom)
        );
        env->SetObjectArrayElement(array, i, sizeObj);
        env->DeleteLocalRef(sizeObj);
    }
    return array;
}

JNI_FUNC(jobjectArray, PdfiumCore, nativeGetPageTextBounds)(JNI_ARGS, jlong pagePtr, jint start, jint count) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    jclass rectCls = env->FindClass("android/graphics/Rect");
    FPDF_TEXTPAGE pageText = FPDFText_LoadPage(page);
    if (pageText == NULL) {
        return env->NewObjectArray(0, rectCls, 0);
    }
    jobjectArray array = textPageBounds(env, rectCls, pageText, start, count);
    FPDFText_ClosePage(pageText);
    return array;
}

JNI_FUNC(jobjectArray, PdfiumCore, nativeGetPageTextBoundsList)(JNI_ARGS, jlong pagePtr, jintArray starts, jintArray counts) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    jclass rectCls = env->FindClass("android/graphics/Rect");
    jclass rectArrayCls = env->FindClass("[Landroid/graphics/Rect;");
    jsize size = env->GetArrayLength(starts);
    if (env->GetArrayLength(counts) != size) {
        return NULL;
    }
    std::vector<jint> startValues(size);
    std::vector<jint> countValues(size);
    if (size > 0) {
        env->GetIntArrayRegion(starts, 0, size, startValues.data());
        env->GetIntArrayRegion(counts, 0, size, countValues.data());
    }
    jobjectArray result = env->NewObjectArray(size, rectArrayCls, NULL);
    if (result == NULL) {
        return NULL;
    }

    FPDF_TEXTPAGE pageText = FPDFText_LoadPage(page);
    for (jsize i = 0; i < size; ++i) {
        jobjectArray bounds = pageText == NULL
            ? env->NewObjectArray(0, rectCls, 0)
            : textPageBounds(env, rectCls, pageText, startValues[i], countValues[i]);
        if (bounds == NULL) {
            result = NULL;
            break;
        }
        env->SetObjectArrayElement(result, i, bounds);
        env->DeleteLocalRef(bounds);
    }
    if (pageText != NULL) {
        FPDFText_ClosePage(pageText);
    }
    return result;
}

JNI_FUNC(jlong, PdfiumCore, nativeLoadTextPage)(JNI_ARGS, jlong pagePtr) {
    FPDF_PAGE page = reinterpret_cast<FPDF_PAGE>(pagePtr);
    if (page == NULL) {
        return 0;
    }

    FPDF_TEXTPAGE textPage = FPDFText_LoadPage(page);
    return reinterpret_cast<jlong>(textPage);
}

JNI_FUNC(void, PdfiumCore, nativeCloseTextPage)(JNI_ARGS, jlong textPagePtr) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage != NULL) {
        FPDFText_ClosePage(textPage);
    }
}

JNI_FUNC(jint, PdfiumCore, nativeTextCountChars)(JNI_ARGS, jlong textPagePtr) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL) {
        return -1;
    }
    return FPDFText_CountChars(textPage);
}

JNI_FUNC(jint, PdfiumCore, nativeCharIndexAtPos)(JNI_ARGS, jlong textPagePtr,
    jdouble x,
    jdouble y,
    jdouble xTolerance,
    jdouble yTolerance
) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL) {
        return -1;
    }
    return FPDFText_GetCharIndexAtPos(textPage, x, y, xTolerance, yTolerance);
}

JNI_FUNC(jboolean, PdfiumCore, nativeLooseCharBox)(JNI_ARGS, jlong textPagePtr,
    jint index,
    jfloatArray out4
) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL || out4 == NULL || env->GetArrayLength(out4) < 4) {
        return false;
    }

    FS_RECTF rect;
    if (!FPDFText_GetLooseCharBox(textPage, index, &rect)) {
        return false;
    }

    jfloat values[4] = {
        static_cast<jfloat>(rect.left),
        static_cast<jfloat>(rect.bottom),
        static_cast<jfloat>(rect.right),
        static_cast<jfloat>(rect.top)
    };
    env->SetFloatArrayRegion(out4, 0, 4, values);
    return true;
}

JNI_FUNC(jboolean, PdfiumCore, nativeTightCharBox)(JNI_ARGS, jlong textPagePtr,
    jint index,
    jfloatArray out4
) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL || out4 == NULL || env->GetArrayLength(out4) < 4) {
        return false;
    }

    double left = 0, right = 0, bottom = 0, top = 0;
    if (!FPDFText_GetCharBox(textPage, index, &left, &right, &bottom, &top)) {
        return false;
    }

    jfloat values[4] = {
        static_cast<jfloat>(left),
        static_cast<jfloat>(bottom),
        static_cast<jfloat>(right),
        static_cast<jfloat>(top)
    };
    env->SetFloatArrayRegion(out4, 0, 4, values);
    return true;
}

JNI_FUNC(jfloatArray, PdfiumCore, nativeTextGetRects)(JNI_ARGS, jlong textPagePtr,
    jint start,
    jint count
) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL || count <= 0) {
        return env->NewFloatArray(0);
    }

    int rectCount = FPDFText_CountRects(textPage, start, count);
    if (rectCount <= 0) {
        return env->NewFloatArray(0);
    }

    std::vector<jfloat> values;
    values.reserve(rectCount * 4);
    for (int i = 0; i < rectCount; i++) {
        double left = 0, top = 0, right = 0, bottom = 0;
        if (!FPDFText_GetRect(textPage, i, &left, &top, &right, &bottom)) {
            continue;
        }
        values.push_back(static_cast<jfloat>(left));
        values.push_back(static_cast<jfloat>(bottom));
        values.push_back(static_cast<jfloat>(right));
        values.push_back(static_cast<jfloat>(top));
    }

    jfloatArray result = env->NewFloatArray(values.size());
    if (result != NULL && !values.empty()) {
        env->SetFloatArrayRegion(result, 0, values.size(), values.data());
    }
    return result;
}

JNI_FUNC(jdoubleArray, PdfiumCore, nativeTextCharMetrics)(JNI_ARGS, jlong textPagePtr,
    jint start,
    jint count
) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL || count <= 0) {
        return env->NewDoubleArray(0);
    }

    int charCount = FPDFText_CountChars(textPage);
    if (charCount <= 0) {
        return env->NewDoubleArray(0);
    }
    if (start < 0) {
        start = 0;
    }
    if (start >= charCount) {
        return env->NewDoubleArray(0);
    }

    int available = charCount - start;
    int safeCount = count < available ? count : available;
    if (safeCount <= 0) {
        return env->NewDoubleArray(0);
    }

    std::vector<jdouble> values;
    values.reserve(static_cast<size_t>(safeCount) * 9);
    for (int k = 0; k < safeCount; k++) {
        int i = start + k;
        double left = 0, bottom = 0, right = 0, top = 0;
        FS_RECTF looseRect;
        if (FPDFText_GetLooseCharBox(textPage, i, &looseRect)) {
            left = looseRect.left;
            bottom = looseRect.bottom;
            right = looseRect.right;
            top = looseRect.top;
        } else if (!FPDFText_GetCharBox(textPage, i, &left, &right, &bottom, &top)) {
            left = bottom = right = top = 0;
        }
        int fontFlags = -1;
        char fontName[128];
        if (FPDFText_GetFontInfo(textPage, i, fontName, sizeof(fontName), &fontFlags) == 0) {
            fontFlags = -1;
        }
        values.push_back(left);
        values.push_back(bottom);
        values.push_back(right);
        values.push_back(top);
        values.push_back(FPDFText_GetFontSize(textPage, i));
        values.push_back(static_cast<jdouble>(FPDFText_GetFontWeight(textPage, i)));
        values.push_back(static_cast<jdouble>(FPDFText_GetUnicode(textPage, i)));
        values.push_back(static_cast<jdouble>(FPDFText_GetCharAngle(textPage, i)));
        values.push_back(static_cast<jdouble>(fontFlags));
    }

    jdoubleArray result = env->NewDoubleArray(values.size());
    if (result != NULL && !values.empty()) {
        env->SetDoubleArrayRegion(result, 0, values.size(), values.data());
    }
    return result;
}

JNI_FUNC(jint, PdfiumCore, nativeCharUnicode)(JNI_ARGS, jlong textPagePtr, jint index) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL) {
        return 0;
    }
    return static_cast<jint>(FPDFText_GetUnicode(textPage, index));
}

JNI_FUNC(jstring, PdfiumCore, nativeTextRange)(JNI_ARGS, jlong textPagePtr,
    jint start,
    jint count
) {
    FPDF_TEXTPAGE textPage = reinterpret_cast<FPDF_TEXTPAGE>(textPagePtr);
    if (textPage == NULL || count <= 0) {
        return env->NewStringUTF("");
    }

    int charCount = FPDFText_CountChars(textPage);
    if (charCount <= 0) {
        return env->NewStringUTF("");
    }
    if (start < 0) {
        start = 0;
    }
    if (start >= charCount) {
        return env->NewStringUTF("");
    }

    int available = charCount - start;
    int safeCount = count < available ? count : available;
    if (safeCount <= 0) {
        return env->NewStringUTF("");
    }

    jchar *str = (jchar *) malloc((safeCount + 1) * sizeof(jchar));
    if (str == NULL) {
        return env->NewStringUTF("");
    }

    int len = FPDFText_GetText(textPage, start, safeCount, str);
    if (len <= 0) {
        free(str);
        return env->NewStringUTF("");
    }

    jstring result = env->NewString(str, len - 1);
    free(str);
    return result;
}

}//extern C
