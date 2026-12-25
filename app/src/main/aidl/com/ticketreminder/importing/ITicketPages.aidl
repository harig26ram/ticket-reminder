package com.ticketreminder.importing;

import android.graphics.Bitmap;
import android.os.ParcelFileDescriptor;

interface ITicketPages {
    Bitmap render(in ParcelFileDescriptor input, int index);
}
