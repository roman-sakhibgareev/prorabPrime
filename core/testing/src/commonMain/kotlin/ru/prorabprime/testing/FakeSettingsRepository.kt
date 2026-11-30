package ru.prorabprime.testing

import kotlinx.coroutines.flow.MutableStateFlow
import ru.prorabprime.domain.model.CoverCrop
import ru.prorabprime.domain.model.ObjectSort
import ru.prorabprime.domain.model.ServerSettings
import ru.prorabprime.domain.repository.SettingsRepository

class FakeSettingsRepository(
    serverSettings: ServerSettings = ServerSettings(baseUrl = "http://192.168.1.10:8080", apiToken = "test-token"),
    objectSort: ObjectSort = ObjectSort.DEFAULT,
    analyticsEnabled: Boolean = true,
) : SettingsRepository {

    override val serverSettings = MutableStateFlow(serverSettings)
    override val objectSort = MutableStateFlow(objectSort)
    override val analyticsEnabled = MutableStateFlow(analyticsEnabled)
    override val coverCrops = MutableStateFlow<Map<String, CoverCrop>>(emptyMap())

    override suspend fun saveCoverCrop(thumbnailPath: String, crop: CoverCrop) {
        coverCrops.value += thumbnailPath to crop
    }

    override suspend fun saveServerSettings(settings: ServerSettings) {
        serverSettings.value = settings
    }

    override suspend fun saveObjectSort(sort: ObjectSort) {
        objectSort.value = sort
    }

    override suspend fun saveAnalyticsEnabled(enabled: Boolean) {
        analyticsEnabled.value = enabled
    }
}
