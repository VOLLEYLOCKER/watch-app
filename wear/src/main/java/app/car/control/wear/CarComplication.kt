package app.car.control.wear

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

class CarComplication : SuspendingComplicationDataSourceService() {

    private fun tap(): PendingIntent =
        PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun build(type: ComplicationType, volts: String?, time: String?): ComplicationData? {
        val desc = PlainComplicationText.Builder("Статус авто").build()
        return when (type) {
            ComplicationType.SHORT_TEXT ->
                ShortTextComplicationData.Builder(
                    PlainComplicationText.Builder(volts?.let { "${it}В" } ?: "—").build(), desc,
                )
                    .setTitle(PlainComplicationText.Builder(time ?: "Авто").build())
                    .setTapAction(tap())
                    .build()
            ComplicationType.LONG_TEXT ->
                LongTextComplicationData.Builder(
                    PlainComplicationText.Builder(
                        if (volts == null && time == null) "Статусу ще немає"
                        else listOfNotNull(volts?.let { "$it В" }, time).joinToString(" · "),
                    ).build(),
                    desc,
                )
                    .setTitle(PlainComplicationText.Builder("Авто").build())
                    .setTapAction(tap())
                    .build()
            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val status = StatusStore.saved(this)["status"].orEmpty()
        return build(request.complicationType, voltsOf(status), timeOf(status))
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, "12.6", "19:31")
}
