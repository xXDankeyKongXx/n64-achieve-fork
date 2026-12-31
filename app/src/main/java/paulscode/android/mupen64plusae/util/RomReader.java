package paulscode.android.mupen64plusae.util;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.Nullable;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.output.ByteArrayOutputStream;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads a whole game into memory, also from zip and 7z files */
public final class RomReader {
    private RomReader() {}

    /** @return null if it can't be read */
    @Nullable
    public static byte[] read(Context context, String romUri, @Nullable String zipUri) {
        if (!TextUtils.isEmpty(zipUri)) {
            RomHeader header = new RomHeader(context, Uri.parse(zipUri));
            if (header.isZip) return extractZip(context, romUri, zipUri);
            return header.is7Zip ? extractSevenZ(context, romUri, zipUri) : null;
        }
        try (ParcelFileDescriptor file = context.getContentResolver().openFileDescriptor(Uri.parse(romUri), "r");
             InputStream in = new FileInputStream(file.getFileDescriptor())) {
            return IOUtils.toByteArray(in);
        } catch (Exception|OutOfMemoryError e) {
            Log.w("RomReader", e);
            return null;
        }
    }

    public static byte[] extractZip(Context context, String romFileName, String zipPathUri) {

        byte[] returnData = null;

        boolean lbFound = false;

        try (ParcelFileDescriptor parcelFileDescriptor = context.getContentResolver().openFileDescriptor(Uri.parse(zipPathUri), "r");
             ZipInputStream zipfile = new ZipInputStream(new FileInputStream(parcelFileDescriptor.getFileDescriptor()))) {

            ZipEntry zipEntry = zipfile.getNextEntry();
            while (zipEntry != null && !lbFound) {

                final String entryName = new File(zipEntry.getName()).getName();
                lbFound = (entryName.equals(romFileName) || romFileName == null) && !zipEntry.isDirectory();

                if (lbFound) {

                    ByteArrayOutputStream streamBuilder = new ByteArrayOutputStream();
                    int numBytesRead;
                    byte[] tempBuffer = new byte[1024*1024];

                    while ( (numBytesRead = zipfile.read(tempBuffer)) != -1 ){
                        streamBuilder.write(tempBuffer, 0, numBytesRead);
                    }

                    returnData = streamBuilder.toByteArray();
                }

                zipEntry = zipfile.getNextEntry();
            }
        } catch (Exception|OutOfMemoryError e) {
            Log.w("RomReader", e);
            returnData = null;
        }

        if (returnData != null && returnData.length == 0) {
            returnData = null;
        }

        return returnData;
    }

    public static byte[] extractSevenZ(Context context, String romFileName, String zipPath)
    {
        byte[] returnData = null;

        boolean lbFound = false;

        try (ParcelFileDescriptor parcelFileDescriptor = context.getContentResolver().openFileDescriptor(Uri.parse(zipPath), "r")) {
            if (parcelFileDescriptor != null) {
                try (FileInputStream fileInputStream = new FileInputStream(parcelFileDescriptor.getFileDescriptor());
                     SevenZFile zipFile = SevenZFile.builder()
                             .setSeekableByteChannel(fileInputStream.getChannel())
                             .get())
                {
                    SevenZArchiveEntry zipEntry;

                    while( (zipEntry = zipFile.getNextEntry()) != null && !lbFound)
                    {
                        InputStream zipStream = new SevenZInputStream(zipFile);
                        final String entryName = new File(zipEntry.getName()).getName();

                        lbFound = (entryName.equals(romFileName) || romFileName == null) && zipEntry.getSize() > 0;

                        if (lbFound) {
                            returnData = new byte[(int) zipEntry.getSize()];

                            int numBytesRead = 0;

                            while (numBytesRead < returnData.length) {
                                numBytesRead += zipStream.read(returnData, numBytesRead, returnData.length - numBytesRead);
                            }

                            if (numBytesRead != returnData.length) {
                                returnData = null;
                            }
                        }
                    }
                }
            }
        } catch (Exception|OutOfMemoryError e) {
            Log.w("RomReader", e);
            returnData = null;
        }

        return returnData;
    }
}
