package com.safemess.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object SafeMessIcons {

    private fun icon(name: String, pathData: PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black), pathBuilder = pathData)
        }.build()
    }

    val Menu: ImageVector by lazy {
        icon("Menu") {
            moveTo(3f, 18f); horizontalLineTo(21f); verticalLineTo(16f); horizontalLineTo(3f); verticalLineTo(18f); close()
            moveTo(3f, 13f); horizontalLineTo(21f); verticalLineTo(11f); horizontalLineTo(3f); verticalLineTo(13f); close()
            moveTo(3f, 6f); verticalLineTo(8f); horizontalLineTo(21f); verticalLineTo(6f); horizontalLineTo(3f); close()
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            moveTo(20f, 11f); horizontalLineTo(7.83f); lineTo(13.42f, 5.41f); lineTo(12f, 4f)
            lineTo(4f, 12f); lineTo(12f, 20f); lineTo(13.41f, 18.59f); lineTo(7.83f, 13f)
            horizontalLineTo(20f); verticalLineTo(11f); close()
        }
    }

    val Send: ImageVector by lazy {
        icon("Send") {
            moveTo(2.01f, 21f); lineTo(23f, 12f); lineTo(2.01f, 3f); lineTo(2f, 10f)
            lineTo(17f, 12f); lineTo(2f, 14f); close()
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            moveTo(15.5f, 14f); horizontalLineTo(14.71f); lineTo(14.43f, 13.73f)
            curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
            curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f); reflectiveCurveTo(3f, 5.91f, 3f, 9.5f)
            reflectiveCurveTo(5.91f, 16f, 9.5f, 16f); curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
            lineTo(14f, 14.71f); verticalLineTo(15.5f); lineTo(19f, 20.49f); lineTo(20.49f, 19f)
            lineTo(15.5f, 14f); close()
            moveTo(9.5f, 14f); curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
            reflectiveCurveTo(7.01f, 5f, 9.5f, 5f); reflectiveCurveTo(14f, 7.01f, 14f, 9.5f)
            reflectiveCurveTo(11.99f, 14f, 9.5f, 14f); close()
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            moveTo(18f, 8f); horizontalLineTo(17f); verticalLineTo(6f)
            curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f); reflectiveCurveTo(7f, 3.24f, 7f, 6f); verticalLineTo(8f)
            horizontalLineTo(6f); curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); verticalLineTo(20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); horizontalLineTo(18f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); verticalLineTo(10f)
            curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
            moveTo(12f, 17f); curveTo(10.9f, 17f, 10f, 16.1f, 10f, 15f)
            reflectiveCurveTo(10.9f, 13f, 12f, 13f); reflectiveCurveTo(14f, 13.9f, 14f, 15f)
            reflectiveCurveTo(13.1f, 17f, 12f, 17f); close()
            moveTo(15.1f, 8f); horizontalLineTo(8.9f); verticalLineTo(6f)
            curveTo(8.9f, 4.29f, 10.29f, 2.9f, 12f, 2.9f)
            reflectiveCurveTo(15.1f, 4.29f, 15.1f, 6f); verticalLineTo(8f); close()
        }
    }

    val VerifiedUser: ImageVector by lazy {
        icon("VerifiedUser") {
            moveTo(12f, 1f); lineTo(3f, 5f); verticalLineTo(11f)
            curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
            curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f); verticalLineTo(5f); close()
            moveTo(10f, 17f); lineTo(6f, 13f); lineTo(7.41f, 11.59f)
            lineTo(10f, 14.17f); lineTo(16.59f, 7.58f); lineTo(18f, 9f); close()
        }
    }

    val Notifications: ImageVector by lazy {
        icon("Notifications") {
            moveTo(12f, 22f); curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f); horizontalLineTo(10f)
            curveTo(10f, 21.1f, 10.89f, 22f, 12f, 22f); close()
            moveTo(18f, 16f); verticalLineTo(11f); curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
            verticalLineTo(4f); curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
            reflectiveCurveTo(10.5f, 3.17f, 10.5f, 4f); verticalLineTo(4.68f)
            curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f); verticalLineTo(16f)
            lineTo(4f, 18f); verticalLineTo(19f); horizontalLineTo(20f); verticalLineTo(18f); close()
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            moveTo(17.65f, 6.35f); curveTo(16.2f, 4.9f, 14.21f, 4f, 12f, 4f)
            curveTo(7.58f, 4f, 4.01f, 7.58f, 4.01f, 12f); reflectiveCurveTo(7.58f, 20f, 12f, 20f)
            curveTo(15.73f, 20f, 18.84f, 17.45f, 19.73f, 14f); horizontalLineTo(17.65f)
            curveTo(16.83f, 16.33f, 14.61f, 18f, 12f, 18f); curveTo(8.69f, 18f, 6f, 15.31f, 6f, 12f)
            reflectiveCurveTo(8.69f, 6f, 12f, 6f); curveTo(13.66f, 6f, 15.14f, 6.69f, 16.22f, 7.78f)
            lineTo(13f, 11f); horizontalLineTo(20f); verticalLineTo(4f); close()
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            moveTo(3f, 17.25f); verticalLineTo(21f); horizontalLineTo(6.75f)
            lineTo(17.81f, 9.94f); lineTo(14.06f, 6.19f); close()
            moveTo(20.71f, 7.04f); curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f); curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f); lineTo(18.88f, 8.87f); close()
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            moveTo(6f, 19f); curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f); horizontalLineTo(16f)
            curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f); verticalLineTo(7f); horizontalLineTo(6f); close()
            moveTo(19f, 4f); horizontalLineTo(15.5f); lineTo(14.5f, 3f); horizontalLineTo(9.5f)
            lineTo(8.5f, 4f); horizontalLineTo(5f); verticalLineTo(6f); horizontalLineTo(19f); close()
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f); lineTo(6.41f, 5f)
            lineTo(5f, 6.41f); lineTo(10.59f, 12f); lineTo(5f, 17.59f); lineTo(6.41f, 19f)
            lineTo(12f, 13.41f); lineTo(17.59f, 19f); lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
        }
    }

    val Image: ImageVector by lazy {
        icon("Image") {
            moveTo(21f, 19f); verticalLineTo(5f); curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
            horizontalLineTo(5f); curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f); verticalLineTo(19f)
            curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f); horizontalLineTo(19f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); close()
            moveTo(8.5f, 13.5f); lineTo(11f, 16.51f); lineTo(14.5f, 12f); lineTo(19f, 18f)
            horizontalLineTo(5f); close()
        }
    }

    val Key: ImageVector by lazy {
        icon("Key") {
            moveTo(12.65f, 10f); curveTo(11.83f, 7.67f, 9.61f, 6f, 7f, 6f)
            curveTo(3.69f, 6f, 1f, 8.69f, 1f, 12f); reflectiveCurveTo(3.69f, 18f, 7f, 18f)
            curveTo(9.61f, 18f, 11.83f, 16.33f, 12.65f, 14f); horizontalLineTo(17f)
            verticalLineTo(18f); horizontalLineTo(21f); verticalLineTo(14f); horizontalLineTo(23f)
            verticalLineTo(10f); close()
            moveTo(7f, 14f); curveTo(5.9f, 14f, 5f, 13.1f, 5f, 12f)
            reflectiveCurveTo(5.9f, 10f, 7f, 10f); reflectiveCurveTo(9f, 10.9f, 9f, 12f)
            reflectiveCurveTo(8.1f, 14f, 7f, 14f); close()
        }
    }

    val DarkMode: ImageVector by lazy {
        icon("DarkMode") {
            moveTo(12f, 3f); curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f); reflectiveCurveTo(7.03f, 21f, 12f, 21f)
            curveTo(16.97f, 21f, 21f, 16.97f, 21f, 12f); curveTo(21f, 11.54f, 20.96f, 11.08f, 20.9f, 10.64f)
            curveTo(19.92f, 12.01f, 18.32f, 12.9f, 16.5f, 12.9f); curveTo(13.52f, 12.9f, 11.1f, 10.48f, 11.1f, 7.5f)
            curveTo(11.1f, 5.69f, 11.99f, 4.08f, 13.36f, 3.1f); curveTo(12.92f, 3.04f, 12.46f, 3f, 12f, 3f); close()
        }
    }

    val LightMode: ImageVector by lazy {
        icon("LightMode") {
            moveTo(12f, 7f); curveTo(9.24f, 7f, 7f, 9.24f, 7f, 12f); reflectiveCurveTo(9.24f, 17f, 12f, 17f)
            reflectiveCurveTo(17f, 14.76f, 17f, 12f); reflectiveCurveTo(14.76f, 7f, 12f, 7f); close()
            moveTo(12f, 2f); lineTo(13.5f, 5f); horizontalLineTo(10.5f); close()
            moveTo(12f, 22f); lineTo(13.5f, 19f); horizontalLineTo(10.5f); close()
            moveTo(2f, 12f); lineTo(5f, 13.5f); verticalLineTo(10.5f); close()
            moveTo(22f, 12f); lineTo(19f, 13.5f); verticalLineTo(10.5f); close()
        }
    }

    val Logout: ImageVector by lazy {
        icon("Logout") {
            moveTo(17f, 7f); lineTo(15.59f, 8.41f); lineTo(18.17f, 11f); horizontalLineTo(8f)
            verticalLineTo(13f); horizontalLineTo(18.17f); lineTo(15.59f, 15.58f); lineTo(17f, 17f)
            lineTo(22f, 12f); close()
            moveTo(4f, 5f); horizontalLineTo(12f); verticalLineTo(3f); horizontalLineTo(4f)
            curveTo(2.9f, 3f, 2f, 3.9f, 2f, 5f); verticalLineTo(19f)
            curveTo(2f, 20.1f, 2.9f, 21f, 4f, 21f); horizontalLineTo(12f); verticalLineTo(19f)
            horizontalLineTo(4f); close()
        }
    }

    val AttachFile: ImageVector by lazy {
        icon("AttachFile") {
            moveTo(16.5f, 6f); verticalLineTo(17.5f)
            curveTo(16.5f, 19.71f, 14.71f, 21.5f, 12.5f, 21.5f)
            reflectiveCurveTo(8.5f, 19.71f, 8.5f, 17.5f); verticalLineTo(5f)
            curveTo(8.5f, 3.62f, 9.62f, 2.5f, 11f, 2.5f)
            reflectiveCurveTo(13.5f, 3.62f, 13.5f, 5f); verticalLineTo(15.5f)
            curveTo(13.5f, 16.05f, 13.05f, 16.5f, 12.5f, 16.5f)
            reflectiveCurveTo(11.5f, 16.05f, 11.5f, 15.5f); verticalLineTo(6f)
            horizontalLineTo(10f); verticalLineTo(15.5f)
            curveTo(10f, 16.88f, 11.12f, 18f, 12.5f, 18f)
            reflectiveCurveTo(15f, 16.88f, 15f, 15.5f); verticalLineTo(5f)
            curveTo(15f, 2.79f, 13.21f, 1f, 11f, 1f)
            reflectiveCurveTo(7f, 2.79f, 7f, 5f); verticalLineTo(17.5f)
            curveTo(7f, 20.54f, 9.46f, 23f, 12.5f, 23f)
            reflectiveCurveTo(18f, 20.54f, 18f, 17.5f); verticalLineTo(6f)
            horizontalLineTo(16.5f); close()
        }
    }

    val Document: ImageVector by lazy {
        icon("Document") {
            moveTo(14f, 2f); horizontalLineTo(6f)
            curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f); verticalLineTo(20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); horizontalLineTo(18f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); verticalLineTo(8f); close()
            moveTo(16f, 18f); horizontalLineTo(8f); verticalLineTo(16f); horizontalLineTo(16f); close()
            moveTo(16f, 14f); horizontalLineTo(8f); verticalLineTo(12f); horizontalLineTo(16f); close()
            moveTo(13f, 9f); verticalLineTo(3.5f); lineTo(18.5f, 9f); close()
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            moveTo(5f, 20f); horizontalLineTo(19f); verticalLineTo(18f); horizontalLineTo(5f); close()
            moveTo(19f, 9f); horizontalLineTo(15f); verticalLineTo(3f); horizontalLineTo(9f)
            verticalLineTo(9f); horizontalLineTo(5f); lineTo(12f, 16f); close()
        }
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            moveTo(19f, 13f); horizontalLineTo(13f); verticalLineTo(19f); horizontalLineTo(11f)
            verticalLineTo(13f); horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(11f)
            verticalLineTo(5f); horizontalLineTo(13f); verticalLineTo(11f); horizontalLineTo(19f); close()
        }
    }

    val PersonAdd: ImageVector by lazy {
        icon("PersonAdd") {
            moveTo(15f, 12f); curveTo(17.21f, 12f, 19f, 10.21f, 19f, 8f)
            reflectiveCurveTo(17.21f, 4f, 15f, 4f); reflectiveCurveTo(11f, 5.79f, 11f, 8f)
            reflectiveCurveTo(12.79f, 12f, 15f, 12f); close()
            moveTo(6f, 10f); verticalLineTo(7f); horizontalLineTo(4f); verticalLineTo(10f)
            horizontalLineTo(1f); verticalLineTo(12f); horizontalLineTo(4f); verticalLineTo(15f)
            horizontalLineTo(6f); verticalLineTo(12f); horizontalLineTo(9f); verticalLineTo(10f); close()
            moveTo(15f, 14f); curveTo(12.33f, 14f, 7f, 15.34f, 7f, 18f)
            verticalLineTo(20f); horizontalLineTo(23f); verticalLineTo(18f)
            curveTo(23f, 15.34f, 17.67f, 14f, 15f, 14f); close()
        }
    }

    val Reply: ImageVector by lazy {
        icon("Reply") {
            moveTo(10f, 9f); verticalLineTo(5f); lineTo(3f, 12f); lineTo(10f, 19f); verticalLineTo(14.9f)
            curveTo(15f, 14.9f, 18.5f, 16.5f, 21f, 20f)
            curveTo(20f, 15f, 17f, 10f, 10f, 9f); close()
        }
    }

    val ContentCopy: ImageVector by lazy {
        icon("ContentCopy") {
            moveTo(16f, 1f); horizontalLineTo(4f); curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
            verticalLineTo(17f); horizontalLineTo(4f); verticalLineTo(3f); horizontalLineTo(16f); close()
            moveTo(19f, 5f); horizontalLineTo(8f); curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f)
            verticalLineTo(21f); curveTo(6f, 22.1f, 6.9f, 23f, 8f, 23f); horizontalLineTo(19f)
            curveTo(20.1f, 23f, 21f, 22.1f, 21f, 21f); verticalLineTo(7f)
            curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f); close()
            moveTo(19f, 21f); horizontalLineTo(8f); verticalLineTo(7f); horizontalLineTo(19f); close()
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f); reflectiveCurveTo(6.48f, 22f, 12f, 22f)
            reflectiveCurveTo(22f, 17.52f, 22f, 12f); reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
            moveTo(13f, 17f); horizontalLineTo(11f); verticalLineTo(11f); horizontalLineTo(13f); close()
            moveTo(13f, 9f); horizontalLineTo(11f); verticalLineTo(7f); horizontalLineTo(13f); close()
        }
    }

    val PushPin: ImageVector by lazy {
        icon("PushPin") {
            moveTo(16f, 12f); verticalLineTo(4f); horizontalLineTo(17f); verticalLineTo(2f)
            horizontalLineTo(7f); verticalLineTo(4f); horizontalLineTo(8f); verticalLineTo(12f)
            lineTo(6f, 14f); verticalLineTo(16f); horizontalLineTo(11.2f); verticalLineTo(22f)
            horizontalLineTo(12.8f); verticalLineTo(16f); horizontalLineTo(18f); verticalLineTo(14f); close()
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            moveTo(9f, 16.17f); lineTo(4.83f, 12f); lineTo(3.41f, 13.41f)
            lineTo(9f, 19f); lineTo(21f, 7f); lineTo(19.59f, 5.59f); close()
        }
    }

    val DoneAll: ImageVector by lazy {
        icon("DoneAll") {
            moveTo(18f, 7f); lineTo(16.59f, 5.59f); lineTo(10.25f, 11.93f); lineTo(11.66f, 13.34f); close()
            moveTo(22.24f, 5.59f); lineTo(11.66f, 16.17f); lineTo(7.48f, 12f); lineTo(6.07f, 13.41f)
            lineTo(11.66f, 19f); lineTo(23.66f, 7f); close()
            moveTo(0.41f, 13.41f); lineTo(6f, 19f); lineTo(7.41f, 17.59f); lineTo(1.83f, 12f); close()
        }
    }

    val KeyboardArrowDown: ImageVector by lazy {
        icon("KeyboardArrowDown") {
            moveTo(7.41f, 8.59f); lineTo(12f, 13.17f); lineTo(16.59f, 8.59f)
            lineTo(18f, 10f); lineTo(12f, 16f); lineTo(6f, 10f); close()
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            moveTo(12f, 4.5f); curveTo(7f, 4.5f, 2.73f, 7.61f, 1f, 12f)
            curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f); reflectiveCurveTo(21.27f, 16.39f, 23f, 12f)
            curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f); close()
            moveTo(12f, 17f); curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
            reflectiveCurveTo(9.24f, 7f, 12f, 7f); reflectiveCurveTo(17f, 9.24f, 17f, 12f)
            reflectiveCurveTo(14.76f, 17f, 12f, 17f); close()
            moveTo(12f, 9f); curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
            reflectiveCurveTo(10.34f, 15f, 12f, 15f); reflectiveCurveTo(15f, 13.66f, 15f, 12f)
            reflectiveCurveTo(13.66f, 9f, 12f, 9f); close()
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            moveTo(12f, 7f); curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
            curveTo(17f, 12.65f, 16.87f, 13.26f, 16.64f, 13.83f); lineTo(19.56f, 16.75f)
            curveTo(21.07f, 15.49f, 22.26f, 13.86f, 23f, 12f)
            curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f)
            curveTo(10.6f, 4.5f, 9.26f, 4.75f, 8.01f, 5.2f); lineTo(10.17f, 7.36f)
            curveTo(10.74f, 7.13f, 11.35f, 7f, 12f, 7f); close()
            moveTo(2f, 4.27f); lineTo(4.28f, 6.55f); lineTo(4.74f, 7.01f)
            curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1f, 12f)
            curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
            curveTo(13.55f, 19.5f, 15.03f, 19.2f, 16.38f, 18.66f); lineTo(16.8f, 19.08f)
            lineTo(19.73f, 22f); lineTo(21f, 20.73f); lineTo(3.27f, 3f); close()
            moveTo(7.53f, 9.8f); lineTo(9.08f, 11.35f)
            curveTo(9.03f, 11.56f, 9f, 11.78f, 9f, 12f)
            curveTo(9f, 13.66f, 10.34f, 15f, 12f, 15f)
            curveTo(12.22f, 15f, 12.44f, 14.97f, 12.65f, 14.92f); lineTo(14.2f, 16.47f)
            curveTo(13.53f, 16.8f, 12.79f, 17f, 12f, 17f)
            curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
            curveTo(7f, 11.21f, 7.2f, 10.47f, 7.53f, 9.8f); close()
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            moveTo(19.14f, 12.94f); curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
            reflectiveCurveTo(19.18f, 11.36f, 19.14f, 11.06f); lineTo(21.16f, 9.48f)
            curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f); lineTo(19.36f, 5.55f)
            curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f); lineTo(16.38f, 6.29f)
            curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f); lineTo(14.4f, 2.81f)
            curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f); horizontalLineTo(10.08f)
            curveTo(9.84f, 2.4f, 9.64f, 2.57f, 9.6f, 2.81f); lineTo(9.24f, 5.35f)
            curveTo(8.65f, 5.59f, 8.12f, 5.92f, 7.62f, 6.29f); lineTo(5.23f, 5.33f)
            curveTo(5.01f, 5.25f, 4.76f, 5.33f, 4.64f, 5.55f); lineTo(2.72f, 8.87f)
            curveTo(2.6f, 9.08f, 2.66f, 9.34f, 2.84f, 9.48f); lineTo(4.86f, 11.06f)
            curveTo(4.82f, 11.36f, 4.8f, 11.69f, 4.8f, 12f); reflectiveCurveTo(4.82f, 12.64f, 4.86f, 12.94f)
            lineTo(2.84f, 14.52f); curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
            lineTo(4.64f, 18.45f); curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
            lineTo(7.62f, 17.71f); curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
            lineTo(9.6f, 21.19f); curveTo(9.64f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
            horizontalLineTo(13.92f); curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.4f, 21.19f)
            lineTo(14.76f, 18.65f); curveTo(15.35f, 18.41f, 15.88f, 18.09f, 16.38f, 17.71f)
            lineTo(18.77f, 18.67f); curveTo(18.99f, 18.75f, 19.24f, 18.67f, 19.36f, 18.45f)
            lineTo(21.28f, 15.13f); curveTo(21.4f, 14.92f, 21.34f, 14.66f, 21.16f, 14.52f); close()
            moveTo(12f, 15.6f); curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
            reflectiveCurveTo(10.02f, 8.4f, 12f, 8.4f); reflectiveCurveTo(15.6f, 10.02f, 15.6f, 12f)
            reflectiveCurveTo(13.98f, 15.6f, 12f, 15.6f); close()
        }
    }

    val ChatBubbleOutline: ImageVector by lazy {
        icon("ChatBubbleOutline") {
            moveTo(20f, 2f); horizontalLineTo(4f)
            curveTo(2.9f, 2f, 2f, 2.9f, 2f, 4f); verticalLineTo(22f)
            lineTo(6f, 18f); horizontalLineTo(20f)
            curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f); verticalLineTo(4f)
            curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f); close()
            moveTo(20f, 16f); horizontalLineTo(6f); lineTo(4f, 18f)
            verticalLineTo(4f); horizontalLineTo(20f); close()
        }
    }

    val RotateLeft: ImageVector by lazy {
        icon("RotateLeft") {
            moveTo(7.11f, 8.53f); lineTo(5.7f, 7.11f); curveTo(4.8f, 8.27f, 4.24f, 9.61f, 4.07f, 11f)
            horizontalLineTo(6.09f); curveTo(6.24f, 10.13f, 6.59f, 9.29f, 7.11f, 8.53f); close()
            moveTo(6.09f, 13f); horizontalLineTo(4.07f); curveTo(4.24f, 14.39f, 4.8f, 15.73f, 5.7f, 16.89f)
            lineTo(7.11f, 15.47f); curveTo(6.59f, 14.71f, 6.24f, 13.87f, 6.09f, 13f); close()
            moveTo(7.1f, 18.32f); curveTo(8.26f, 19.22f, 9.61f, 19.76f, 11f, 19.93f)
            verticalLineTo(17.91f); curveTo(10.13f, 17.75f, 9.29f, 17.41f, 8.53f, 16.89f); close()
            moveTo(13f, 4.07f); verticalLineTo(1f); lineTo(8.45f, 5.55f); lineTo(13f, 10f); verticalLineTo(6.09f)
            curveTo(15.84f, 6.57f, 18f, 9.03f, 18f, 12f); curveTo(18f, 14.97f, 15.84f, 17.43f, 13f, 17.91f)
            verticalLineTo(19.93f); curveTo(16.95f, 19.44f, 20f, 16.08f, 20f, 12f)
            curveTo(20f, 7.92f, 16.95f, 4.56f, 13f, 4.07f); close()
        }
    }

    val RotateRight: ImageVector by lazy {
        icon("RotateRight") {
            moveTo(15.55f, 5.55f); lineTo(11f, 1f); verticalLineTo(4.07f)
            curveTo(7.06f, 4.56f, 4f, 7.92f, 4f, 12f); curveTo(4f, 16.08f, 7.05f, 19.44f, 11f, 19.93f)
            verticalLineTo(17.91f); curveTo(8.16f, 17.43f, 6f, 14.97f, 6f, 12f)
            curveTo(6f, 9.03f, 8.16f, 6.57f, 11f, 6.09f); verticalLineTo(10f); close()
            moveTo(19.93f, 11f); curveTo(19.76f, 9.61f, 19.2f, 8.27f, 18.3f, 7.11f)
            lineTo(16.89f, 8.53f); curveTo(17.41f, 9.29f, 17.76f, 10.13f, 17.91f, 11f); close()
            moveTo(13f, 17.91f); verticalLineTo(19.93f); curveTo(14.39f, 19.76f, 15.73f, 19.22f, 16.9f, 18.32f)
            lineTo(15.48f, 16.9f); curveTo(14.71f, 17.41f, 13.87f, 17.75f, 13f, 17.91f); close()
            moveTo(16.89f, 15.47f); lineTo(18.31f, 16.89f); curveTo(19.21f, 15.73f, 19.76f, 14.39f, 19.93f, 13f)
            horizontalLineTo(17.91f); curveTo(17.76f, 13.87f, 17.41f, 14.71f, 16.89f, 15.47f); close()
        }
    }

    val SelectAll: ImageVector by lazy {
        icon("SelectAll") {
            moveTo(3f, 5f); horizontalLineTo(5f); verticalLineTo(3f); curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f); close()
            moveTo(3f, 13f); horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(3f); close()
            moveTo(7f, 21f); horizontalLineTo(9f); verticalLineTo(19f); horizontalLineTo(7f); close()
            moveTo(3f, 9f); horizontalLineTo(5f); verticalLineTo(7f); horizontalLineTo(3f); close()
            moveTo(13f, 3f); horizontalLineTo(11f); verticalLineTo(5f); horizontalLineTo(13f); close()
            moveTo(19f, 3f); verticalLineTo(5f); horizontalLineTo(21f); curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f); close()
            moveTo(5f, 21f); verticalLineTo(19f); horizontalLineTo(3f); curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f); close()
            moveTo(3f, 17f); horizontalLineTo(5f); verticalLineTo(15f); horizontalLineTo(3f); close()
            moveTo(9f, 3f); horizontalLineTo(7f); verticalLineTo(5f); horizontalLineTo(9f); close()
            moveTo(11f, 21f); horizontalLineTo(13f); verticalLineTo(19f); horizontalLineTo(11f); close()
            moveTo(19f, 13f); horizontalLineTo(21f); verticalLineTo(11f); horizontalLineTo(19f); close()
            moveTo(19f, 21f); curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); horizontalLineTo(19f); close()
            moveTo(19f, 9f); horizontalLineTo(21f); verticalLineTo(7f); horizontalLineTo(19f); close()
            moveTo(19f, 17f); horizontalLineTo(21f); verticalLineTo(15f); horizontalLineTo(19f); close()
            moveTo(15f, 21f); horizontalLineTo(17f); verticalLineTo(19f); horizontalLineTo(15f); close()
            moveTo(15f, 5f); horizontalLineTo(17f); verticalLineTo(3f); horizontalLineTo(15f); close()
            moveTo(7f, 17f); horizontalLineTo(17f); verticalLineTo(7f); horizontalLineTo(7f); close()
            moveTo(9f, 9f); horizontalLineTo(15f); verticalLineTo(15f); horizontalLineTo(9f); close()
        }
    }

    val PlayArrow: ImageVector by lazy {
        icon("PlayArrow") {
            moveTo(8f, 5f); verticalLineTo(19f); lineTo(19f, 12f); close()
        }
    }

    val Schedule: ImageVector by lazy {
        icon("Schedule") {
            moveTo(11.99f, 2f); curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f); reflectiveCurveTo(6.47f, 22f, 11.99f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f); reflectiveCurveTo(17.52f, 2f, 11.99f, 2f); close()
            moveTo(12f, 20f); curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f); reflectiveCurveTo(7.58f, 4f, 12f, 4f)
            reflectiveCurveTo(20f, 7.58f, 20f, 12f); reflectiveCurveTo(16.42f, 20f, 12f, 20f); close()
            moveTo(12.5f, 7f); horizontalLineTo(11f); verticalLineTo(13f); lineTo(16.25f, 16.15f)
            lineTo(17f, 14.92f); lineTo(12.5f, 12.25f); close()
        }
    }

    val Translate: ImageVector by lazy {
        icon("Translate") {
            moveTo(12.87f, 15.07f); lineTo(10.33f, 12.56f); lineTo(10.36f, 12.53f)
            curveTo(12.1f, 10.59f, 13.34f, 8.36f, 14.07f, 6f); horizontalLineTo(17f); verticalLineTo(4f)
            horizontalLineTo(10f); verticalLineTo(2f); horizontalLineTo(8f); verticalLineTo(4f); horizontalLineTo(1f)
            verticalLineTo(5.99f); horizontalLineTo(12.17f); curveTo(11.5f, 7.92f, 10.44f, 9.75f, 9f, 11.35f)
            curveTo(8.07f, 10.32f, 7.3f, 9.19f, 6.69f, 8f); horizontalLineTo(4.69f)
            curveTo(5.42f, 9.63f, 6.42f, 11.17f, 7.67f, 12.56f); lineTo(2.58f, 17.58f); lineTo(4f, 19f)
            lineTo(9f, 14f); lineTo(12.11f, 17.11f); close()
            moveTo(18.5f, 10f); horizontalLineTo(16.5f); lineTo(12f, 22f); horizontalLineTo(14f)
            lineTo(15.12f, 19f); horizontalLineTo(19.87f); lineTo(21f, 22f); horizontalLineTo(23f); close()
            moveTo(15.88f, 17f); lineTo(17.5f, 12.67f); lineTo(19.12f, 17f); close()
        }
    }
}
