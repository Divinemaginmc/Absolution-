package com.absolute.maginx.ui

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoFolderTest {
    @Test fun onlyExactCreativeFolderOnPrimaryStorageIsAccepted() {
        assertTrue(VideoFiles.isCreativeFolder(Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload%2FMAGIN-X-Creative")))
        assertFalse(VideoFiles.isCreativeFolder(Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")))
        assertFalse(VideoFiles.isCreativeFolder(Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload%2Fmagin-x-creative")))
        assertFalse(VideoFiles.isCreativeFolder(Uri.parse("content://other.provider/tree/primary%3ADownload%2FMAGIN-X-Creative")))
        assertFalse(VideoFiles.isCreativeFolder(Uri.parse("content://com.android.externalstorage.documents/tree/1234-ABCD%3ADownload%2FMAGIN-X-Creative")))
    }
}
