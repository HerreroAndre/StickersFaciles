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

fun selectedSourceFiles(data: Intent?): List<String> = try {
    buildList {
        data?.clipData?.let { clips ->
            require(clips.itemCount <= com.dmc.stickersfaciles.feature.whatsapp.domain.SharedImportPolicy.MAX_FILES)
            for (i in 0 until clips.itemCount) {
                require(clips.getItemAt(i).intent == null)
                clips.getItemAt(i).uri?.let { add(it) }
            }
        }
        data?.data?.let { add(it) }
    }.filter { it.scheme == "content" && !it.authority.isNullOrBlank() && it.fragment == null }.map(Uri::toString).distinct()
} catch (_: Exception) { emptyList() }
