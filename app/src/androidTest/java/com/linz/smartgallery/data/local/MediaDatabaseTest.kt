package com.linz.smartgallery.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.linz.smartgallery.domain.model.MediaType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaDatabaseTest {
    private lateinit var database: MediaDatabase
    private lateinit var dao: MediaDao

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.mediaDao()
    }

    @After
    fun closeDatabase() = database.close()

    @Test
    fun emptyDatabaseReturnsZeroCounts() = runBlocking {
        assertEquals(0L, dao.count())
        assertEquals(0L, dao.aggregate().imageCount)
    }

    @Test
    fun upsertOrdersAggregatesAndRemovesInBatches() = runBlocking {
        val olderImage = entity(MediaType.IMAGE, 1, 100, 10)
        val recentVideo = entity(MediaType.VIDEO, 2, 300, 30)
        val middleImage = entity(MediaType.IMAGE, 3, 200, null)
        dao.upsertAll(listOf(olderImage, recentVideo, middleImage))

        assertEquals(listOf(2L, 3L, 1L), dao.getAllOrdered().map { it.id })
        val aggregate = dao.aggregate()
        assertEquals(2L, aggregate.imageCount)
        assertEquals(1L, aggregate.videoCount)
        assertEquals(10L, aggregate.imageSizeBytes)
        assertEquals(30L, aggregate.videoSizeBytes)
        assertEquals(1L, aggregate.unknownSizeCount)

        dao.upsertAll(listOf(recentVideo.copy(displayName = "updated")))
        assertEquals("updated", dao.getByContentUris(listOf(recentVideo.contentUri)).single().displayName)

        dao.deleteByContentUris(listOf(olderImage.contentUri))
        assertEquals(2L, dao.count())
    }

    @Test
    fun entityRoundTripPreservesDomainFields() {
        val entity = entity(MediaType.VIDEO, 9, 900, 99)
        val domain = entity.toDomain()
        assertEquals(entity.id, domain.id)
        assertEquals(entity.contentUri, domain.uri.toString())
        assertEquals(MediaType.VIDEO, domain.mediaType)
        assertEquals(entity.generationModified, domain.generationModified)
        assertEquals(entity, domain.toEntity())
    }

    private fun entity(
        type: MediaType,
        id: Long,
        effectiveDate: Long,
        sizeBytes: Long?,
    ) = MediaEntity(
        mediaType = type.name,
        id = id,
        contentUri = "content://media/${type.name.lowercase()}/$id",
        displayName = "item-$id",
        mimeType = if (type == MediaType.IMAGE) "image/jpeg" else "video/mp4",
        sizeBytes = sizeBytes,
        dateTakenMillis = effectiveDate,
        dateAddedMillis = effectiveDate - 1,
        dateModifiedMillis = effectiveDate - 2,
        effectiveDateMillis = effectiveDate,
        width = 100,
        height = 100,
        durationMs = if (type == MediaType.VIDEO) 1_000 else null,
        relativePath = "DCIM/Test/",
        bucketId = "test",
        bucketName = "Test",
        generationAdded = 1,
        generationModified = 2,
    )
}
