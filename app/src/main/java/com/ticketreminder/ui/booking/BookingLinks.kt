package com.ticketreminder.ui.booking

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

private const val PNR_ENQUIRY_URL = "https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.jsp?locale=en"

internal fun openPnrEnquiry(context: Context) = openBookingLink(context, PNR_ENQUIRY_URL)

internal fun openBookingLink(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Install a browser to open this link.", Toast.LENGTH_LONG).show()
    }
}
