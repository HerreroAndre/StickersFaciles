package com.dmc.stickersfaciles.feature.whatsapp

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

fun sourceTreeIntent(initial: String?): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    .apply { initial?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(it)) } }

fun sourceFilesIntent(initial: String?): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    .apply { initial?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(it)) } }

fun selectedSourceFiles(data: Intent?): List<String> = buildList {
    data?.clipData?.let { clips -> for (i in 0 until clips.itemCount) clips.getItemAt(i).uri?.let { add(it) } }
    data?.data?.let { add(it) }
}.filter { it.scheme == "content" }.map(Uri::toString).distinct()
