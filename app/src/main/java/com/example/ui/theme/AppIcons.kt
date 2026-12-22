package com.example.ui.theme

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/** Material vector icons used by FlowReader without bundling `material-icons-extended`. */
object AppIcons {
    val FormatListBulleted: ImageVector
        get() = _FormatListBulleted ?: (materialIcon(name = "FormatListBulleted", autoMirror = true) {
            materialPath {
                moveTo(4f, 10.5f)
                curveToRelative(-0.83f, 0f, -1.5f, 0.67f, -1.5f, 1.5f)
                reflectiveCurveToRelative(0.67f, 1.5f, 1.5f, 1.5f)
                reflectiveCurveToRelative(1.5f, -0.67f, 1.5f, -1.5f)
                reflectiveCurveToRelative(-0.67f, -1.5f, -1.5f, -1.5f)
                close()
                moveTo(4f, 4.5f)
                curveToRelative(-0.83f, 0f, -1.5f, 0.67f, -1.5f, 1.5f)
                reflectiveCurveTo(3.17f, 7.5f, 4f, 7.5f)
                reflectiveCurveTo(5.5f, 6.83f, 5.5f, 6f)
                reflectiveCurveTo(4.83f, 4.5f, 4f, 4.5f)
                close()
                moveTo(4f, 16.5f)
                curveToRelative(-0.83f, 0f, -1.5f, 0.68f, -1.5f, 1.5f)
                reflectiveCurveToRelative(0.68f, 1.5f, 1.5f, 1.5f)
                reflectiveCurveToRelative(1.5f, -0.68f, 1.5f, -1.5f)
                reflectiveCurveToRelative(-0.67f, -1.5f, -1.5f, -1.5f)
                close()
                moveTo(7f, 19f)
                horizontalLineToRelative(14f)
                verticalLineToRelative(-2f)
                lineTo(7f, 17f)
                verticalLineToRelative(2f)
                close()
                moveTo(7f, 13f)
                horizontalLineToRelative(14f)
                verticalLineToRelative(-2f)
                lineTo(7f, 11f)
                verticalLineToRelative(2f)
                close()
                moveTo(7f, 5f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(14f)
                lineTo(21f, 5f)
                lineTo(7f, 5f)
                close()
            }
        }).also { _FormatListBulleted = it }
    private var _FormatListBulleted: ImageVector? = null

    val Logout: ImageVector
        get() = _Logout ?: (materialIcon(name = "Logout", autoMirror = true) {
            materialPath {
                moveTo(17f, 7f)
                lineToRelative(-1.41f, 1.41f)
                lineTo(18.17f, 11f)
                horizontalLineTo(8f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(10.17f)
                lineToRelative(-2.58f, 2.58f)
                lineTo(17f, 17f)
                lineToRelative(5f, -5f)
                close()
                moveTo(4f, 5f)
                horizontalLineToRelative(8f)
                verticalLineTo(3f)
                horizontalLineTo(4f)
                curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
                verticalLineToRelative(14f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(8f)
                verticalLineToRelative(-2f)
                horizontalLineTo(4f)
                verticalLineTo(5f)
                close()
            }
        }).also { _Logout = it }
    private var _Logout: ImageVector? = null

    val MenuBook: ImageVector
        get() = _MenuBook ?: (materialIcon(name = "MenuBook", autoMirror = true) {
            materialPath {
                moveTo(21f, 5f)
                curveToRelative(-1.11f, -0.35f, -2.33f, -0.5f, -3.5f, -0.5f)
                curveToRelative(-1.95f, 0f, -4.05f, 0.4f, -5.5f, 1.5f)
                curveToRelative(-1.45f, -1.1f, -3.55f, -1.5f, -5.5f, -1.5f)
                reflectiveCurveTo(2.45f, 4.9f, 1f, 6f)
                verticalLineToRelative(14.65f)
                curveToRelative(0f, 0.25f, 0.25f, 0.5f, 0.5f, 0.5f)
                curveToRelative(0.1f, 0f, 0.15f, -0.05f, 0.25f, -0.05f)
                curveTo(3.1f, 20.45f, 5.05f, 20f, 6.5f, 20f)
                curveToRelative(1.95f, 0f, 4.05f, 0.4f, 5.5f, 1.5f)
                curveToRelative(1.35f, -0.85f, 3.8f, -1.5f, 5.5f, -1.5f)
                curveToRelative(1.65f, 0f, 3.35f, 0.3f, 4.75f, 1.05f)
                curveToRelative(0.1f, 0.05f, 0.15f, 0.05f, 0.25f, 0.05f)
                curveToRelative(0.25f, 0f, 0.5f, -0.25f, 0.5f, -0.5f)
                verticalLineTo(6f)
                curveTo(22.4f, 5.55f, 21.75f, 5.25f, 21f, 5f)
                close()
                moveTo(21f, 18.5f)
                curveToRelative(-1.1f, -0.35f, -2.3f, -0.5f, -3.5f, -0.5f)
                curveToRelative(-1.7f, 0f, -4.15f, 0.65f, -5.5f, 1.5f)
                verticalLineTo(8f)
                curveToRelative(1.35f, -0.85f, 3.8f, -1.5f, 5.5f, -1.5f)
                curveToRelative(1.2f, 0f, 2.4f, 0.15f, 3.5f, 0.5f)
                verticalLineTo(18.5f)
                close()
            }
            materialPath {
                moveTo(17.5f, 10.5f)
                curveToRelative(0.88f, 0f, 1.73f, 0.09f, 2.5f, 0.26f)
                verticalLineTo(9.24f)
                curveTo(19.21f, 9.09f, 18.36f, 9f, 17.5f, 9f)
                curveToRelative(-1.7f, 0f, -3.24f, 0.29f, -4.5f, 0.83f)
                verticalLineToRelative(1.66f)
                curveTo(14.13f, 10.85f, 15.7f, 10.5f, 17.5f, 10.5f)
                close()
            }
            materialPath {
                moveTo(13f, 12.49f)
                verticalLineToRelative(1.66f)
                curveToRelative(1.13f, -0.64f, 2.7f, -0.99f, 4.5f, -0.99f)
                curveToRelative(0.88f, 0f, 1.73f, 0.09f, 2.5f, 0.26f)
                verticalLineTo(11.9f)
                curveToRelative(-0.79f, -0.15f, -1.64f, -0.24f, -2.5f, -0.24f)
                curveTo(15.8f, 11.66f, 14.26f, 11.96f, 13f, 12.49f)
                close()
            }
            materialPath {
                moveTo(17.5f, 14.33f)
                curveToRelative(-1.7f, 0f, -3.24f, 0.29f, -4.5f, 0.83f)
                verticalLineToRelative(1.66f)
                curveToRelative(1.13f, -0.64f, 2.7f, -0.99f, 4.5f, -0.99f)
                curveToRelative(0.88f, 0f, 1.73f, 0.09f, 2.5f, 0.26f)
                verticalLineToRelative(-1.52f)
                curveTo(19.21f, 14.41f, 18.36f, 14.33f, 17.5f, 14.33f)
                close()
            }
        }).also { _MenuBook = it }
    private var _MenuBook: ImageVector? = null

    val Sort: ImageVector
        get() = _Sort ?: (materialIcon(name = "Sort", autoMirror = true) {
            materialPath {
                moveTo(3f, 18f)
                horizontalLineToRelative(6f)
                verticalLineToRelative(-2f)
                lineTo(3f, 16f)
                verticalLineToRelative(2f)
                close()
                moveTo(3f, 6f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(18f)
                lineTo(21f, 6f)
                lineTo(3f, 6f)
                close()
                moveTo(3f, 13f)
                horizontalLineToRelative(12f)
                verticalLineToRelative(-2f)
                lineTo(3f, 11f)
                verticalLineToRelative(2f)
                close()
            }
        }).also { _Sort = it }
    private var _Sort: ImageVector? = null

    val OutlinedHelpOutline: ImageVector
        get() = _OutlinedHelpOutline ?: (materialIcon(name = "OutlinedHelpOutline", autoMirror = true) {
            materialPath {
                moveTo(11f, 18f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(-2f)
                horizontalLineToRelative(-2f)
                verticalLineToRelative(2f)
                close()
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
                reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
                reflectiveCurveTo(17.52f, 2f, 12f, 2f)
                close()
                moveTo(12f, 20f)
                curveToRelative(-4.41f, 0f, -8f, -3.59f, -8f, -8f)
                reflectiveCurveToRelative(3.59f, -8f, 8f, -8f)
                reflectiveCurveToRelative(8f, 3.59f, 8f, 8f)
                reflectiveCurveToRelative(-3.59f, 8f, -8f, 8f)
                close()
                moveTo(12f, 6f)
                curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f)
                horizontalLineToRelative(2f)
                curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
                reflectiveCurveToRelative(2f, 0.9f, 2f, 2f)
                curveToRelative(0f, 2f, -3f, 1.75f, -3f, 5f)
                horizontalLineToRelative(2f)
                curveToRelative(0f, -2.25f, 3f, -2.5f, 3f, -5f)
                curveToRelative(0f, -2.21f, -1.79f, -4f, -4f, -4f)
                close()
            }
        }).also { _OutlinedHelpOutline = it }
    private var _OutlinedHelpOutline: ImageVector? = null

    val AddPhotoAlternate: ImageVector
        get() = _AddPhotoAlternate ?: (materialIcon(name = "AddPhotoAlternate") {
            materialPath {
                moveTo(19f, 7f)
                verticalLineToRelative(2.99f)
                reflectiveCurveToRelative(-1.99f, 0.01f, -2f, 0f)
                lineTo(17f, 7f)
                horizontalLineToRelative(-3f)
                reflectiveCurveToRelative(0.01f, -1.99f, 0f, -2f)
                horizontalLineToRelative(3f)
                lineTo(17f, 2f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(3f)
                horizontalLineToRelative(3f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-3f)
                close()
                moveTo(16f, 11f)
                lineTo(16f, 8f)
                horizontalLineToRelative(-3f)
                lineTo(13f, 5f)
                lineTo(5f, 5f)
                curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
                verticalLineToRelative(12f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(12f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                verticalLineToRelative(-8f)
                horizontalLineToRelative(-3f)
                close()
                moveTo(5f, 19f)
                lineToRelative(3f, -4f)
                lineToRelative(2f, 3f)
                lineToRelative(3f, -4f)
                lineToRelative(4f, 5f)
                lineTo(5f, 19f)
                close()
            }
        }).also { _AddPhotoAlternate = it }
    private var _AddPhotoAlternate: ImageVector? = null

    val AutoStories: ImageVector
        get() = _AutoStories ?: (materialIcon(name = "AutoStories") {
            materialPath {
                moveTo(19f, 1f)
                lineToRelative(-5f, 5f)
                verticalLineToRelative(11f)
                lineToRelative(5f, -4.5f)
                lineTo(19f, 1f)
                close()
                moveTo(1f, 6f)
                verticalLineToRelative(14.65f)
                curveToRelative(0f, 0.25f, 0.25f, 0.5f, 0.5f, 0.5f)
                curveToRelative(0.1f, 0f, 0.15f, -0.05f, 0.25f, -0.05f)
                curveTo(3.1f, 20.45f, 5.05f, 20f, 6.5f, 20f)
                curveToRelative(1.95f, 0f, 4.05f, 0.4f, 5.5f, 1.5f)
                lineTo(12f, 6f)
                curveToRelative(-1.45f, -1.1f, -3.55f, -1.5f, -5.5f, -1.5f)
                reflectiveCurveTo(2.45f, 4.9f, 1f, 6f)
                close()
                moveTo(23f, 19.5f)
                lineTo(23f, 6f)
                curveToRelative(-0.6f, -0.45f, -1.25f, -0.75f, -2f, -1f)
                verticalLineToRelative(13.5f)
                curveToRelative(-1.1f, -0.35f, -2.3f, -0.5f, -3.5f, -0.5f)
                curveToRelative(-1.7f, 0f, -4.15f, 0.65f, -5.5f, 1.5f)
                verticalLineToRelative(2f)
                curveToRelative(1.35f, -0.85f, 3.8f, -1.5f, 5.5f, -1.5f)
                curveToRelative(1.65f, 0f, 3.35f, 0.3f, 4.75f, 1.05f)
                curveToRelative(0.1f, 0.05f, 0.15f, 0.05f, 0.25f, 0.05f)
                curveToRelative(0.25f, 0f, 0.5f, -0.25f, 0.5f, -0.5f)
                verticalLineToRelative(-1.1f)
                close()
            }
        }).also { _AutoStories = it }
    private var _AutoStories: ImageVector? = null

    val BookmarkAdd: ImageVector
        get() = _BookmarkAdd ?: (materialIcon(name = "BookmarkAdd") {
            materialPath {
                moveTo(21f, 7f)
                horizontalLineToRelative(-2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                verticalLineTo(7f)
                horizontalLineToRelative(-2f)
                verticalLineTo(5f)
                horizontalLineToRelative(2f)
                verticalLineTo(3f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(2f)
                verticalLineTo(7f)
                close()
                moveTo(19f, 21f)
                lineToRelative(-7f, -3f)
                lineToRelative(-7f, 3f)
                verticalLineTo(5f)
                curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
                lineToRelative(7f, 0f)
                curveToRelative(-0.63f, 0.84f, -1f, 1.87f, -1f, 3f)
                curveToRelative(0f, 2.76f, 2.24f, 5f, 5f, 5f)
                curveToRelative(0.34f, 0f, 0.68f, -0.03f, 1f, -0.1f)
                verticalLineTo(21f)
                close()
            }
        }).also { _BookmarkAdd = it }
    private var _BookmarkAdd: ImageVector? = null

    val CloudDone: ImageVector
        get() = _CloudDone ?: (materialIcon(name = "CloudDone") {
            materialPath {
                moveTo(19.35f, 10.04f)
                curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
                curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
                curveToRelative(0f, 3.31f, 2.69f, 6f, 6f, 6f)
                horizontalLineToRelative(13f)
                curveToRelative(2.76f, 0f, 5f, -2.24f, 5f, -5f)
                curveToRelative(0f, -2.64f, -2.05f, -4.78f, -4.65f, -4.96f)
                close()
                moveTo(10f, 17f)
                lineToRelative(-3.5f, -3.5f)
                lineToRelative(1.41f, -1.41f)
                lineTo(10f, 14.17f)
                lineTo(15.18f, 9f)
                lineToRelative(1.41f, 1.41f)
                lineTo(10f, 17f)
                close()
            }
        }).also { _CloudDone = it }
    private var _CloudDone: ImageVector? = null

    val CloudOff: ImageVector
        get() = _CloudOff ?: (materialIcon(name = "CloudOff") {
            materialPath {
                moveTo(19.35f, 10.04f)
                curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                curveToRelative(-1.48f, 0f, -2.85f, 0.43f, -4.01f, 1.17f)
                lineToRelative(1.46f, 1.46f)
                curveTo(10.21f, 6.23f, 11.08f, 6f, 12f, 6f)
                curveToRelative(3.04f, 0f, 5.5f, 2.46f, 5.5f, 5.5f)
                verticalLineToRelative(0.5f)
                horizontalLineTo(19f)
                curveToRelative(1.66f, 0f, 3f, 1.34f, 3f, 3f)
                curveToRelative(0f, 1.13f, -0.64f, 2.11f, -1.56f, 2.62f)
                lineToRelative(1.45f, 1.45f)
                curveTo(23.16f, 18.16f, 24f, 16.68f, 24f, 15f)
                curveToRelative(0f, -2.64f, -2.05f, -4.78f, -4.65f, -4.96f)
                close()
                moveTo(3f, 5.27f)
                lineToRelative(2.75f, 2.74f)
                curveTo(2.56f, 8.15f, 0f, 10.77f, 0f, 14f)
                curveToRelative(0f, 3.31f, 2.69f, 6f, 6f, 6f)
                horizontalLineToRelative(11.73f)
                lineToRelative(2f, 2f)
                lineTo(21f, 20.73f)
                lineTo(4.27f, 4f)
                lineTo(3f, 5.27f)
                close()
                moveTo(7.73f, 10f)
                lineToRelative(8f, 8f)
                horizontalLineTo(6f)
                curveToRelative(-2.21f, 0f, -4f, -1.79f, -4f, -4f)
                reflectiveCurveToRelative(1.79f, -4f, 4f, -4f)
                horizontalLineToRelative(1.73f)
                close()
            }
        }).also { _CloudOff = it }
    private var _CloudOff: ImageVector? = null

    val CloudSync: ImageVector
        get() = _CloudSync ?: (materialIcon(name = "CloudSync") {
            materialPath {
                moveTo(21.5f, 14.98f)
                curveToRelative(-0.02f, 0f, -0.03f, 0f, -0.05f, 0.01f)
                curveTo(21.2f, 13.3f, 19.76f, 12f, 18f, 12f)
                curveToRelative(-1.4f, 0f, -2.6f, 0.83f, -3.16f, 2.02f)
                curveTo(13.26f, 14.1f, 12f, 15.4f, 12f, 17f)
                curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
                lineToRelative(6.5f, -0.02f)
                curveToRelative(1.38f, 0f, 2.5f, -1.12f, 2.5f, -2.5f)
                reflectiveCurveTo(22.88f, 14.98f, 21.5f, 14.98f)
                close()
                moveTo(10f, 4.26f)
                verticalLineToRelative(2.09f)
                curveTo(7.67f, 7.18f, 6f, 9.39f, 6f, 12f)
                curveToRelative(0f, 1.77f, 0.78f, 3.34f, 2f, 4.44f)
                verticalLineTo(14f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(6f)
                horizontalLineTo(4f)
                verticalLineToRelative(-2f)
                horizontalLineToRelative(2.73f)
                curveTo(5.06f, 16.54f, 4f, 14.4f, 4f, 12f)
                curveTo(4f, 8.27f, 6.55f, 5.15f, 10f, 4.26f)
                close()
                moveTo(20f, 6f)
                horizontalLineToRelative(-2.73f)
                curveToRelative(1.43f, 1.26f, 2.41f, 3.01f, 2.66f, 5f)
                lineToRelative(-2.02f, 0f)
                curveTo(17.68f, 9.64f, 16.98f, 8.45f, 16f, 7.56f)
                verticalLineTo(10f)
                horizontalLineToRelative(-2f)
                verticalLineTo(4f)
                horizontalLineToRelative(6f)
                verticalLineTo(6f)
                close()
            }
        }).also { _CloudSync = it }
    private var _CloudSync: ImageVector? = null

    val CollectionsBookmark: ImageVector
        get() = _CollectionsBookmark ?: (materialIcon(name = "CollectionsBookmark") {
            materialPath {
                moveTo(4f, 6f)
                horizontalLineTo(2f)
                verticalLineToRelative(14f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(14f)
                verticalLineToRelative(-2f)
                horizontalLineTo(4f)
                verticalLineTo(6f)
                close()
            }
            materialPath {
                moveTo(20f, 2f)
                lineTo(8f, 2f)
                curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
                verticalLineToRelative(12f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(12f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(22f, 4f)
                curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
                close()
                moveTo(20f, 12f)
                lineToRelative(-2.5f, -1.5f)
                lineTo(15f, 12f)
                lineTo(15f, 4f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(8f)
                close()
            }
        }).also { _CollectionsBookmark = it }
    private var _CollectionsBookmark: ImageVector? = null

    val CreateNewFolder: ImageVector
        get() = _CreateNewFolder ?: (materialIcon(name = "CreateNewFolder") {
            materialPath {
                moveTo(20f, 6f)
                horizontalLineToRelative(-8f)
                lineToRelative(-2f, -2f)
                lineTo(4f, 4f)
                curveToRelative(-1.11f, 0f, -1.99f, 0.89f, -1.99f, 2f)
                lineTo(2f, 18f)
                curveToRelative(0f, 1.11f, 0.89f, 2f, 2f, 2f)
                horizontalLineToRelative(16f)
                curveToRelative(1.11f, 0f, 2f, -0.89f, 2f, -2f)
                lineTo(22f, 8f)
                curveToRelative(0f, -1.11f, -0.89f, -2f, -2f, -2f)
                close()
                moveTo(19f, 14f)
                horizontalLineToRelative(-3f)
                verticalLineToRelative(3f)
                horizontalLineToRelative(-2f)
                verticalLineToRelative(-3f)
                horizontalLineToRelative(-3f)
                verticalLineToRelative(-2f)
                horizontalLineToRelative(3f)
                lineTo(14f, 9f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(3f)
                horizontalLineToRelative(3f)
                verticalLineToRelative(2f)
                close()
            }
        }).also { _CreateNewFolder = it }
    private var _CreateNewFolder: ImageVector? = null

    val DeleteOutline: ImageVector
        get() = _DeleteOutline ?: (materialIcon(name = "DeleteOutline") {
            materialPath {
                moveTo(6f, 19f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(8f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(18f, 7f)
                lineTo(6f, 7f)
                verticalLineToRelative(12f)
                close()
                moveTo(8f, 9f)
                horizontalLineToRelative(8f)
                verticalLineToRelative(10f)
                lineTo(8f, 19f)
                lineTo(8f, 9f)
                close()
                moveTo(15.5f, 4f)
                lineToRelative(-1f, -1f)
                horizontalLineToRelative(-5f)
                lineToRelative(-1f, 1f)
                lineTo(5f, 4f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(14f)
                lineTo(19f, 4f)
                close()
            }
        }).also { _DeleteOutline = it }
    private var _DeleteOutline: ImageVector? = null

    val DeleteSweep: ImageVector
        get() = _DeleteSweep ?: (materialIcon(name = "DeleteSweep") {
            materialPath {
                moveTo(15f, 16f)
                horizontalLineToRelative(4f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-4f)
                close()
                moveTo(15f, 8f)
                horizontalLineToRelative(7f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-7f)
                close()
                moveTo(15f, 12f)
                horizontalLineToRelative(6f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-6f)
                close()
                moveTo(3f, 18f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(6f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(13f, 8f)
                lineTo(3f, 8f)
                verticalLineToRelative(10f)
                close()
                moveTo(14f, 5f)
                horizontalLineToRelative(-3f)
                lineToRelative(-1f, -1f)
                lineTo(6f, 4f)
                lineTo(5f, 5f)
                lineTo(2f, 5f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(12f)
                close()
            }
        }).also { _DeleteSweep = it }
    private var _DeleteSweep: ImageVector? = null

    val DevicesFold: ImageVector
        get() = _DevicesFold ?: (materialIcon(name = "DevicesFold") {
            materialPath {
                moveTo(20f, 3f)
                horizontalLineToRelative(-3f)
                curveToRelative(0f, -1.43f, -1.47f, -2.4f, -2.79f, -1.84f)
                lineToRelative(-3f, 1.29f)
                curveTo(10.48f, 2.76f, 10f, 3.49f, 10f, 4.29f)
                verticalLineTo(19f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(8f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                verticalLineTo(5f)
                curveTo(22f, 3.9f, 21.1f, 3f, 20f, 3f)
                close()
                moveTo(20f, 19f)
                horizontalLineToRelative(-5.33f)
                lineToRelative(1.12f, -0.48f)
                curveTo(16.52f, 18.2f, 17f, 17.48f, 17f, 16.68f)
                verticalLineTo(5f)
                horizontalLineToRelative(3f)
                verticalLineTo(19f)
                close()
            }
            materialPath {
                moveTo(2f, 3f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 19f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 15f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 11f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 7f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(6f, 3f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(6f, 19f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
        }).also { _DevicesFold = it }
    private var _DevicesFold: ImageVector? = null

    val FolderOpen: ImageVector
        get() = _FolderOpen ?: (materialIcon(name = "FolderOpen") {
            materialPath {
                moveTo(20f, 6f)
                horizontalLineToRelative(-8f)
                lineToRelative(-2f, -2f)
                lineTo(4f, 4f)
                curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
                lineTo(2f, 18f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(16f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(22f, 8f)
                curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
                close()
                moveTo(20f, 18f)
                lineTo(4f, 18f)
                lineTo(4f, 8f)
                horizontalLineToRelative(16f)
                verticalLineToRelative(10f)
                close()
            }
        }).also { _FolderOpen = it }
    private var _FolderOpen: ImageVector? = null

    val FormatSize: ImageVector
        get() = _FormatSize ?: (materialIcon(name = "FormatSize") {
            materialPath {
                moveTo(9f, 4f)
                verticalLineToRelative(3f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(12f)
                horizontalLineToRelative(3f)
                lineTo(17f, 7f)
                horizontalLineToRelative(5f)
                lineTo(22f, 4f)
                lineTo(9f, 4f)
                close()
                moveTo(3f, 12f)
                horizontalLineToRelative(3f)
                verticalLineToRelative(7f)
                horizontalLineToRelative(3f)
                verticalLineToRelative(-7f)
                horizontalLineToRelative(3f)
                lineTo(12f, 9f)
                lineTo(3f, 9f)
                verticalLineToRelative(3f)
                close()
            }
        }).also { _FormatSize = it }
    private var _FormatSize: ImageVector? = null

    val OfflinePin: ImageVector
        get() = _OfflinePin ?: (materialIcon(name = "OfflinePin") {
            materialPath {
                moveTo(12f, 2f)
                curveTo(6.5f, 2f, 2f, 6.5f, 2f, 12f)
                reflectiveCurveToRelative(4.5f, 10f, 10f, 10f)
                reflectiveCurveToRelative(10f, -4.5f, 10f, -10f)
                reflectiveCurveTo(17.5f, 2f, 12f, 2f)
                close()
                moveTo(17f, 18f)
                horizontalLineTo(7f)
                verticalLineToRelative(-2f)
                horizontalLineToRelative(10f)
                verticalLineTo(18f)
                close()
                moveTo(10.3f, 14f)
                lineTo(7f, 10.7f)
                lineToRelative(1.4f, -1.4f)
                lineToRelative(1.9f, 1.9f)
                lineToRelative(5.3f, -5.3f)
                lineTo(17f, 7.3f)
                lineTo(10.3f, 14f)
                close()
            }
        }).also { _OfflinePin = it }
    private var _OfflinePin: ImageVector? = null

    val Storage: ImageVector
        get() = _Storage ?: (materialIcon(name = "Storage") {
            materialPath {
                moveTo(2f, 20f)
                horizontalLineToRelative(20f)
                verticalLineToRelative(-4f)
                lineTo(2f, 16f)
                verticalLineToRelative(4f)
                close()
                moveTo(4f, 17f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                lineTo(4f, 19f)
                verticalLineToRelative(-2f)
                close()
                moveTo(2f, 4f)
                verticalLineToRelative(4f)
                horizontalLineToRelative(20f)
                lineTo(22f, 4f)
                lineTo(2f, 4f)
                close()
                moveTo(6f, 7f)
                lineTo(4f, 7f)
                lineTo(4f, 5f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                close()
                moveTo(2f, 14f)
                horizontalLineToRelative(20f)
                verticalLineToRelative(-4f)
                lineTo(2f, 10f)
                verticalLineToRelative(4f)
                close()
                moveTo(4f, 11f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                lineTo(4f, 13f)
                verticalLineToRelative(-2f)
                close()
            }
        }).also { _Storage = it }
    private var _Storage: ImageVector? = null

    val Sync: ImageVector
        get() = _Sync ?: (materialIcon(name = "Sync") {
            materialPath {
                moveTo(12f, 4f)
                lineTo(12f, 1f)
                lineTo(8f, 5f)
                lineToRelative(4f, 4f)
                lineTo(12f, 6f)
                curveToRelative(3.31f, 0f, 6f, 2.69f, 6f, 6f)
                curveToRelative(0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
                lineToRelative(1.46f, 1.46f)
                curveTo(19.54f, 15.03f, 20f, 13.57f, 20f, 12f)
                curveToRelative(0f, -4.42f, -3.58f, -8f, -8f, -8f)
                close()
                moveTo(12f, 18f)
                curveToRelative(-3.31f, 0f, -6f, -2.69f, -6f, -6f)
                curveToRelative(0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
                lineTo(5.24f, 7.74f)
                curveTo(4.46f, 8.97f, 4f, 10.43f, 4f, 12f)
                curveToRelative(0f, 4.42f, 3.58f, 8f, 8f, 8f)
                verticalLineToRelative(3f)
                lineToRelative(4f, -4f)
                lineToRelative(-4f, -4f)
                verticalLineToRelative(3f)
                close()
            }
        }).also { _Sync = it }
    private var _Sync: ImageVector? = null

    val OutlinedAutoStories: ImageVector
        get() = _OutlinedAutoStories ?: (materialIcon(name = "OutlinedAutoStories") {
            materialPath {
                moveTo(22.47f, 5.2f)
                curveTo(22f, 4.96f, 21.51f, 4.76f, 21f, 4.59f)
                verticalLineToRelative(12.03f)
                curveTo(19.86f, 16.21f, 18.69f, 16f, 17.5f, 16f)
                curveToRelative(-1.9f, 0f, -3.78f, 0.54f, -5.5f, 1.58f)
                verticalLineTo(5.48f)
                curveTo(10.38f, 4.55f, 8.51f, 4f, 6.5f, 4f)
                curveTo(4.71f, 4f, 3.02f, 4.44f, 1.53f, 5.2f)
                curveTo(1.2f, 5.36f, 1f, 5.71f, 1f, 6.08f)
                verticalLineToRelative(12.08f)
                curveToRelative(0f, 0.58f, 0.47f, 0.99f, 1f, 0.99f)
                curveToRelative(0.16f, 0f, 0.32f, -0.04f, 0.48f, -0.12f)
                curveTo(3.69f, 18.4f, 5.05f, 18f, 6.5f, 18f)
                curveToRelative(2.07f, 0f, 3.98f, 0.82f, 5.5f, 2f)
                curveToRelative(1.52f, -1.18f, 3.43f, -2f, 5.5f, -2f)
                curveToRelative(1.45f, 0f, 2.81f, 0.4f, 4.02f, 1.04f)
                curveToRelative(0.16f, 0.08f, 0.32f, 0.12f, 0.48f, 0.12f)
                curveToRelative(0.52f, 0f, 1f, -0.41f, 1f, -0.99f)
                verticalLineTo(6.08f)
                curveTo(23f, 5.71f, 22.8f, 5.36f, 22.47f, 5.2f)
                close()
                moveTo(10f, 16.62f)
                curveTo(8.86f, 16.21f, 7.69f, 16f, 6.5f, 16f)
                curveToRelative(-1.19f, 0f, -2.36f, 0.21f, -3.5f, 0.62f)
                verticalLineTo(6.71f)
                curveTo(4.11f, 6.24f, 5.28f, 6f, 6.5f, 6f)
                curveTo(7.7f, 6f, 8.89f, 6.25f, 10f, 6.72f)
                verticalLineTo(16.62f)
                close()
                moveTo(19f, 0.5f)
                lineToRelative(-5f, 5f)
                verticalLineTo(15f)
                lineToRelative(5f, -4.5f)
                verticalLineTo(0.5f)
                close()
            }
        }).also { _OutlinedAutoStories = it }
    private var _OutlinedAutoStories: ImageVector? = null

    val OutlinedBookmarkBorder: ImageVector
        get() = _OutlinedBookmarkBorder ?: (materialIcon(name = "OutlinedBookmarkBorder") {
            materialPath {
                moveTo(17f, 3f)
                lineTo(7f, 3f)
                curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
                verticalLineToRelative(16f)
                lineToRelative(7f, -3f)
                lineToRelative(7f, 3f)
                lineTo(19f, 5f)
                curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
                close()
                moveTo(17f, 18f)
                lineToRelative(-5f, -2.18f)
                lineTo(7f, 18f)
                lineTo(7f, 5f)
                horizontalLineToRelative(10f)
                verticalLineToRelative(13f)
                close()
            }
        }).also { _OutlinedBookmarkBorder = it }
    private var _OutlinedBookmarkBorder: ImageVector? = null

    val OutlinedCloudSync: ImageVector
        get() = _OutlinedCloudSync ?: (materialIcon(name = "OutlinedCloudSync") {
            materialPath {
                moveTo(21.5f, 14.98f)
                curveToRelative(-0.02f, 0f, -0.03f, 0f, -0.05f, 0.01f)
                curveTo(21.2f, 13.3f, 19.76f, 12f, 18f, 12f)
                curveToRelative(-1.4f, 0f, -2.6f, 0.83f, -3.16f, 2.02f)
                curveTo(13.26f, 14.1f, 12f, 15.4f, 12f, 17f)
                curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
                lineToRelative(6.5f, -0.02f)
                curveToRelative(1.38f, 0f, 2.5f, -1.12f, 2.5f, -2.5f)
                reflectiveCurveTo(22.88f, 14.98f, 21.5f, 14.98f)
                close()
                moveTo(21.51f, 18f)
                lineTo(21.51f, 18f)
                lineTo(15f, 18f)
                curveToRelative(-0.55f, 0f, -1f, -0.45f, -1f, -1f)
                reflectiveCurveToRelative(0.45f, -1f, 1f, -1f)
                horizontalLineToRelative(1.25f)
                verticalLineToRelative(-0.25f)
                curveToRelative(0f, -0.97f, 0.78f, -1.75f, 1.75f, -1.75f)
                reflectiveCurveToRelative(1.75f, 0.78f, 1.75f, 1.75f)
                verticalLineTo(17f)
                curveToRelative(0f, 0f, 1.75f, 0f, 1.76f, 0f)
                curveToRelative(0.28f, 0f, 0.5f, 0.22f, 0.5f, 0.5f)
                curveTo(22f, 17.77f, 21.78f, 18f, 21.51f, 18f)
                close()
                moveTo(10f, 4.26f)
                verticalLineToRelative(2.09f)
                curveTo(7.67f, 7.18f, 6f, 9.39f, 6f, 12f)
                curveToRelative(0f, 1.77f, 0.78f, 3.34f, 2f, 4.44f)
                verticalLineTo(14f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(6f)
                horizontalLineTo(4f)
                verticalLineToRelative(-2f)
                horizontalLineToRelative(2.73f)
                curveTo(5.06f, 16.54f, 4f, 14.4f, 4f, 12f)
                curveTo(4f, 8.27f, 6.55f, 5.15f, 10f, 4.26f)
                close()
                moveTo(20f, 6f)
                horizontalLineToRelative(-2.73f)
                curveToRelative(1.43f, 1.26f, 2.41f, 3.01f, 2.66f, 5f)
                lineToRelative(-2.02f, 0f)
                curveTo(17.68f, 9.64f, 16.98f, 8.45f, 16f, 7.56f)
                verticalLineTo(10f)
                horizontalLineToRelative(-2f)
                verticalLineTo(4f)
                horizontalLineToRelative(6f)
                verticalLineTo(6f)
                close()
            }
        }).also { _OutlinedCloudSync = it }
    private var _OutlinedCloudSync: ImageVector? = null

    val OutlinedCollections: ImageVector
        get() = _OutlinedCollections ?: (materialIcon(name = "OutlinedCollections") {
            materialPath {
                moveTo(20f, 4f)
                verticalLineToRelative(12f)
                lineTo(8f, 16f)
                lineTo(8f, 4f)
                horizontalLineToRelative(12f)
                moveToRelative(0f, -2f)
                lineTo(8f, 2f)
                curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
                verticalLineToRelative(12f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(12f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(22f, 4f)
                curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
                close()
                moveTo(11.5f, 11.67f)
                lineToRelative(1.69f, 2.26f)
                lineToRelative(2.48f, -3.1f)
                lineTo(19f, 15f)
                lineTo(9f, 15f)
                close()
                moveTo(2f, 6f)
                verticalLineToRelative(14f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(14f)
                verticalLineToRelative(-2f)
                lineTo(4f, 20f)
                lineTo(4f, 6f)
                lineTo(2f, 6f)
                close()
            }
        }).also { _OutlinedCollections = it }
    private var _OutlinedCollections: ImageVector? = null

    val OutlinedCollectionsBookmark: ImageVector
        get() = _OutlinedCollectionsBookmark ?: (materialIcon(name = "OutlinedCollectionsBookmark") {
            materialPath {
                moveTo(4f, 6f)
                lineTo(2f, 6f)
                verticalLineToRelative(14f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(14f)
                verticalLineToRelative(-2f)
                lineTo(4f, 20f)
                lineTo(4f, 6f)
                close()
                moveTo(20f, 2f)
                lineTo(8f, 2f)
                curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
                verticalLineToRelative(12f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(12f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(22f, 4f)
                curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
                close()
                moveTo(17f, 4f)
                verticalLineToRelative(5f)
                lineToRelative(-1f, -0.75f)
                lineTo(15f, 9f)
                lineTo(15f, 4f)
                horizontalLineToRelative(2f)
                close()
                moveTo(20f, 16f)
                lineTo(8f, 16f)
                lineTo(8f, 4f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(9f)
                lineToRelative(3f, -2.25f)
                lineTo(19f, 13f)
                lineTo(19f, 4f)
                horizontalLineToRelative(1f)
                verticalLineToRelative(12f)
                close()
            }
        }).also { _OutlinedCollectionsBookmark = it }
    private var _OutlinedCollectionsBookmark: ImageVector? = null

    val OutlinedDevicesFold: ImageVector
        get() = _OutlinedDevicesFold ?: (materialIcon(name = "OutlinedDevicesFold") {
            materialPath {
                moveTo(20f, 3f)
                horizontalLineToRelative(-3f)
                curveToRelative(0f, -1.44f, -1.47f, -2.4f, -2.79f, -1.84f)
                lineToRelative(-3f, 1.29f)
                curveTo(10.48f, 2.76f, 10f, 3.49f, 10f, 4.29f)
                verticalLineTo(19f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(8f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                verticalLineTo(5f)
                curveTo(22f, 3.9f, 21.1f, 3f, 20f, 3f)
                close()
                moveTo(15f, 16.68f)
                lineToRelative(-3f, 1.29f)
                verticalLineTo(4.29f)
                lineTo(15f, 3f)
                verticalLineTo(16.68f)
                close()
                moveTo(20f, 19f)
                horizontalLineToRelative(-5.33f)
                lineToRelative(1.12f, -0.48f)
                curveTo(16.52f, 18.2f, 17f, 17.48f, 17f, 16.68f)
                verticalLineTo(5f)
                horizontalLineToRelative(3f)
                verticalLineTo(19f)
                close()
            }
            materialPath {
                moveTo(2f, 3f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 19f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 15f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 11f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(2f, 7f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(6f, 3f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
            materialPath {
                moveTo(6f, 19f)
                horizontalLineToRelative(2f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-2f)
                close()
            }
        }).also { _OutlinedDevicesFold = it }
    private var _OutlinedDevicesFold: ImageVector? = null

    val OutlinedFolderOpen: ImageVector
        get() = _OutlinedFolderOpen ?: (materialIcon(name = "OutlinedFolderOpen") {
            materialPath {
                moveTo(20f, 6f)
                horizontalLineToRelative(-8f)
                lineToRelative(-2f, -2f)
                lineTo(4f, 4f)
                curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
                lineTo(2f, 18f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                horizontalLineToRelative(16f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(22f, 8f)
                curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
                close()
                moveTo(20f, 18f)
                lineTo(4f, 18f)
                lineTo(4f, 8f)
                horizontalLineToRelative(16f)
                verticalLineToRelative(10f)
                close()
            }
        }).also { _OutlinedFolderOpen = it }
    private var _OutlinedFolderOpen: ImageVector? = null

    val OutlinedOfflinePin: ImageVector
        get() = _OutlinedOfflinePin ?: (materialIcon(name = "OutlinedOfflinePin") {
            materialPath {
                moveTo(12f, 2f)
                curveTo(6.5f, 2f, 2f, 6.5f, 2f, 12f)
                reflectiveCurveToRelative(4.5f, 10f, 10f, 10f)
                reflectiveCurveToRelative(10f, -4.5f, 10f, -10f)
                reflectiveCurveTo(17.5f, 2f, 12f, 2f)
                close()
                moveTo(12f, 20f)
                curveToRelative(-4.41f, 0f, -8f, -3.59f, -8f, -8f)
                reflectiveCurveToRelative(3.59f, -8f, 8f, -8f)
                reflectiveCurveToRelative(8f, 3.59f, 8f, 8f)
                reflectiveCurveToRelative(-3.59f, 8f, -8f, 8f)
                close()
                moveTo(7f, 15f)
                horizontalLineToRelative(10f)
                verticalLineToRelative(2f)
                lineTo(7f, 17f)
                close()
                moveTo(10.3f, 11.2f)
                lineTo(8.4f, 9.3f)
                lineTo(7f, 10.7f)
                lineToRelative(3.3f, 3.3f)
                lineTo(17f, 7.3f)
                lineToRelative(-1.4f, -1.4f)
                close()
            }
        }).also { _OutlinedOfflinePin = it }
    private var _OutlinedOfflinePin: ImageVector? = null

    val OutlinedTouchApp: ImageVector
        get() = _OutlinedTouchApp ?: (materialIcon(name = "OutlinedTouchApp") {
            materialPath {
                moveTo(18.19f, 12.44f)
                lineToRelative(-3.24f, -1.62f)
                curveToRelative(1.29f, -1f, 2.12f, -2.56f, 2.12f, -4.32f)
                curveToRelative(0f, -3.03f, -2.47f, -5.5f, -5.5f, -5.5f)
                reflectiveCurveToRelative(-5.5f, 2.47f, -5.5f, 5.5f)
                curveToRelative(0f, 2.13f, 1.22f, 3.98f, 3f, 4.89f)
                verticalLineToRelative(3.26f)
                curveToRelative(-2.15f, -0.46f, -2.02f, -0.44f, -2.26f, -0.44f)
                curveToRelative(-0.53f, 0f, -1.03f, 0.21f, -1.41f, 0.59f)
                lineTo(4f, 16.22f)
                lineToRelative(5.09f, 5.09f)
                curveTo(9.52f, 21.75f, 10.12f, 22f, 10.74f, 22f)
                horizontalLineToRelative(6.3f)
                curveToRelative(0.98f, 0f, 1.81f, -0.7f, 1.97f, -1.67f)
                lineToRelative(0.8f, -4.71f)
                curveTo(20.03f, 14.32f, 19.38f, 13.04f, 18.19f, 12.44f)
                close()
                moveTo(17.84f, 15.29f)
                lineTo(17.04f, 20f)
                horizontalLineToRelative(-6.3f)
                curveToRelative(-0.09f, 0f, -0.17f, -0.04f, -0.24f, -0.1f)
                lineToRelative(-3.68f, -3.68f)
                lineToRelative(4.25f, 0.89f)
                verticalLineTo(6.5f)
                curveToRelative(0f, -0.28f, 0.22f, -0.5f, 0.5f, -0.5f)
                curveToRelative(0.28f, 0f, 0.5f, 0.22f, 0.5f, 0.5f)
                verticalLineToRelative(6f)
                horizontalLineToRelative(1.76f)
                lineToRelative(3.46f, 1.73f)
                curveTo(17.69f, 14.43f, 17.91f, 14.86f, 17.84f, 15.29f)
                close()
                moveTo(8.07f, 6.5f)
                curveToRelative(0f, -1.93f, 1.57f, -3.5f, 3.5f, -3.5f)
                reflectiveCurveToRelative(3.5f, 1.57f, 3.5f, 3.5f)
                curveToRelative(0f, 0.95f, -0.38f, 1.81f, -1f, 2.44f)
                verticalLineTo(6.5f)
                curveToRelative(0f, -1.38f, -1.12f, -2.5f, -2.5f, -2.5f)
                curveToRelative(-1.38f, 0f, -2.5f, 1.12f, -2.5f, 2.5f)
                verticalLineToRelative(2.44f)
                curveTo(8.45f, 8.31f, 8.07f, 7.45f, 8.07f, 6.5f)
                close()
            }
        }).also { _OutlinedTouchApp = it }
    private var _OutlinedTouchApp: ImageVector? = null
}
