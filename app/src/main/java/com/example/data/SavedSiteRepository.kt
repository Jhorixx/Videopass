package com.example.data

import com.example.shield.AdBlockEngine
import kotlinx.coroutines.flow.Flow

class SavedSiteRepository(
    private val dao: SavedSiteDao,
) {
    val savedSites: Flow<List<SavedSiteEntity>> = dao.observeAllSites()

    suspend fun saveOrToggleSite(url: String, title: String): Boolean {
        val existing = dao.getByUrl(url)
        return if (existing != null) {
            dao.deleteById(existing.id)
            false
        } else {
            val cleanTitle = title.trim().ifEmpty {
                AdBlockEngine.extractRootDomainFromUrl(url)
            }
            val now = System.currentTimeMillis()
            dao.upsert(
                SavedSiteEntity(
                    title = cleanTitle,
                    url = url,
                    rootDomain = AdBlockEngine.extractRootDomainFromUrl(url),
                    savedAtMillis = now,
                    lastVisitedMillis = now,
                ),
            )
            true
        }
    }

    suspend fun saveSiteExplicit(url: String, title: String) {
        val existing = dao.getByUrl(url)
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim().ifEmpty {
            AdBlockEngine.extractRootDomainFromUrl(url)
        }
        dao.upsert(
            SavedSiteEntity(
                id = existing?.id ?: 0L,
                title = cleanTitle,
                url = url,
                rootDomain = AdBlockEngine.extractRootDomainFromUrl(url),
                savedAtMillis = existing?.savedAtMillis ?: now,
                lastVisitedMillis = now,
            ),
        )
    }

    suspend fun touchVisitedIfSaved(url: String, title: String) {
        val existing = dao.getByUrl(url) ?: return
        val cleanTitle = title.trim().ifEmpty { existing.title }
        dao.updateVisit(url = url, title = cleanTitle, timestampMillis = System.currentTimeMillis())
    }

    suspend fun deleteSite(id: Long) {
        dao.deleteById(id)
    }
}
