
package com.yuyan.imemodule.data.theme

object ThemePreset {

    val PixelLight = Theme.Builtin(
        name = "PixelLight",
        isDark = false,
        keyboardResources = 0x0,
        barColor = 0xffeeeeee.toInt(),
        keyboardColor = 0xffE3E4EA.toInt(),
        keyBackgroundColor = 0xffFCFCFC.toInt(),
        keyTextColor = 0xff212121.toInt(),
        accentKeyBackgroundColor = 0xff4285f4.toInt(),
        accentKeyTextColor = 0xffffffff.toInt(),
        keyPressHighlightColor = 0x1f000000,
        popupBackgroundColor = 0xffeeeeee.toInt(),
        functionKeyBackgroundColor = 0xffB7BDC4.toInt(),
        functionKeyPressHighlightColor = 0x1f000000,
        deleteSwipeHintBackgroundColor = 0xffB7BDC4.toInt(),
    )

    val PixelDark = Theme.Builtin(
        name = "PixelDark",
        isDark = true,
        keyboardResources = 0x0,
        barColor = 0xff373737.toInt(),
        keyboardColor = 0xff2d2d2d.toInt(),
        keyBackgroundColor = 0xff464646.toInt(),
        keyTextColor = 0xfffafafa.toInt(),
        accentKeyBackgroundColor = 0xff5e97f6.toInt(),
        accentKeyTextColor = 0xffffffff.toInt(),
        keyPressHighlightColor = 0x33ffffff,
        popupBackgroundColor = 0xff373737.toInt(),
        functionKeyBackgroundColor = 0xff4a4a4a.toInt(),
        functionKeyPressHighlightColor = 0x1fffffff,
        deleteSwipeHintBackgroundColor = 0xff4a4a4a.toInt(),
    )

    val IceSkyBlue = Theme.Builtin(
        name = "晴空冰蓝",
        isDark = false,
        keyboardResources = 0,
        barColor = 0xFFE2E8F0.toInt(),
        keyboardColor = 0xFFE2E8F0.toInt(),
        keyBackgroundColor = 0xFFFFFFFF.toInt(),
        keyTextColor = 0xFF37474F.toInt(),
        accentKeyBackgroundColor = 0xFF0C77FF.toInt(),
        accentKeyTextColor = 0xFFFFFFFF.toInt(),
        keyPressHighlightColor = 0x1F000000,
        popupBackgroundColor = 0xFFD9DBDD.toInt(),
        functionKeyBackgroundColor = 0xFFFFFFFF.toInt(),
        functionKeyPressHighlightColor = 0x1F000000,
        deleteKeyBackgroundColor = 0xFFFCD6D6.toInt(),
        deleteSwipeHintBackgroundColor = 0xFFFCD6D6.toInt(),
        clearKeyBackgroundColor = 0xFF9EDADB.toInt(),
        returnKeyBackgroundColor = 0xFFC9CED1.toInt(),
        shiftKeyBackgroundColor = 0xFFC9CED1.toInt(),
        shiftKeyActiveBackgroundColor = 0xFF5CB5AB.toInt(),
        shiftKeyLockBackgroundColor = 0xFF5CB5AB.toInt(),
        langKeyBackgroundColor = 0xFF9EDADB.toInt(),
        symbolKeyBackgroundColor = 0xFFF9D694.toInt(),
        numberKeyBackgroundColor = 0xFF92B1AB.toInt(),
        sideSymbolKeyBackgroundColor = 0xFFFFFFFF.toInt(),
        sideSymbolKeyTextColor = 0xFF37474F.toInt(),
        sideSymbolKeyPressColor = 0x1F000000,
        toolbarTextColor = 0xFF37474F.toInt(),
        toolbarActiveIconColor = 0xFF007AFF.toInt(),
        candidateTextColor = 0xFF37474F.toInt(),
    )

    val BlackGoldLuxury = Theme.Builtin(
        name = "黑金尊享",
        isDark = true,
        keyboardResources = 0,
        barColor = 0xff222222.toInt(),
        keyboardColor = 0xff181818.toInt(),
        keyBackgroundColor = 0xff2A2A2A.toInt(),
        keyTextColor = 0xffF5D061.toInt(),
        accentKeyBackgroundColor = 0xffD4AF37.toInt(),
        accentKeyTextColor = 0xff121212.toInt(),
        keyPressHighlightColor = 0x33ffffff,
        popupBackgroundColor = 0xff222222.toInt(),
        functionKeyBackgroundColor = 0xff333333.toInt(),
        functionKeyPressHighlightColor = 0x1fffffff,
        deleteSwipeHintBackgroundColor = 0xff333333.toInt(),
        toolbarTextColor = 0xffF5D061.toInt(),
        toolbarActiveIconColor = 0xffD4AF37.toInt(),
    )

    val NordLight = Theme.Builtin(
        name = "NordLight",
        isDark = false,
        keyboardResources = 0x0,
        barColor = 0xffE5E9F0.toInt(),
        keyboardColor = 0xffECEFF4.toInt(),
        keyBackgroundColor = 0xfffbfbfc.toInt(),
        keyTextColor = 0xff2E3440.toInt(),
        accentKeyBackgroundColor = 0xff5E81AC.toInt(),
        accentKeyTextColor = 0xffECEFF4.toInt(),
        keyPressHighlightColor = 0x1f000000,
        popupBackgroundColor = 0xffE5E9F0.toInt(),
        functionKeyBackgroundColor = 0xffD8DEE9.toInt(),
        functionKeyPressHighlightColor = 0x1f000000,
        deleteSwipeHintBackgroundColor = 0xffD8DEE9.toInt(),
    )

    val NordDark = Theme.Builtin(
        name = "NordDark",
        isDark = true,
        keyboardResources = 0x0,
        barColor = 0xff434C5E.toInt(),
        keyboardColor = 0xff2E3440.toInt(),
        keyBackgroundColor = 0xff4C566A.toInt(),
        keyTextColor = 0xffECEFF4.toInt(),
        accentKeyBackgroundColor = 0xff88C0D0.toInt(),
        accentKeyTextColor = 0xff2E3440.toInt(),
        keyPressHighlightColor = 0x33ffffff,
        popupBackgroundColor = 0xff434C5E.toInt(),
        functionKeyBackgroundColor = 0xff4C566A.toInt(),
        functionKeyPressHighlightColor = 0x1fffffff,
        deleteSwipeHintBackgroundColor = 0xff4C566A.toInt(),
    )

    /**
     * transparent background with semi-transparent white keys
     */
    val TransparentDark = Theme.Builtin(
        name = "TransparentDark",
        isDark = true,
        keyboardResources = 0x0,
        barColor = 0x4c000000,
        keyboardColor = 0x00000000,
        keyBackgroundColor = 0x4bffffff,
        keyTextColor = 0xffffffff.toInt(),
        accentKeyBackgroundColor = 0xff5e97f6.toInt(),
        accentKeyTextColor = 0xffffffff.toInt(),
        keyPressHighlightColor = 0x1f000000,
        popupBackgroundColor = 0xff373737.toInt(),
        functionKeyBackgroundColor = 0x4bffffff,
        functionKeyPressHighlightColor = 0x1fffffff,
        deleteSwipeHintBackgroundColor = 0x4bffffff,
    )

    /**
     * transparent background with semi-transparent black keys
     */
    val TransparentLight = Theme.Builtin(
        name = "TransparentLight",
        isDark = false,
        keyboardResources = 0x0,
        barColor = 0x26000000,
        keyboardColor = 0x00000000,
        keyBackgroundColor = 0x4bffffff,
        keyTextColor = 0xff000000.toInt(),
        accentKeyBackgroundColor = 0xff5e97f6.toInt(),
        accentKeyTextColor = 0xffffffff.toInt(),
        keyPressHighlightColor = 0x1f000000,
        popupBackgroundColor = 0xffeeeeee.toInt(),
        functionKeyBackgroundColor = 0x5affffff,
        functionKeyPressHighlightColor = 0x1f000000,
        deleteSwipeHintBackgroundColor = 0x5affffff,
    )
}
