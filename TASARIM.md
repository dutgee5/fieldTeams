# Saha Görev — Tasarım Belgesi

## 1. Mimari ve Veri Akışı
- **Android İstemci (MVVM + Offline-First):**
  - `ui/`: Jetpack Compose ekranları (`Login`, `TaskList`, `TaskDetail`, `ConflictResolutionDialog`) yalnızca `StateFlow` dinler ve kullanıcı olaylarını ViewModel'e iletir.
  - `domain/`: Saf Kotlin modeller, iş kuralları (`TaskRules`, `SyncStatusResolver`) ve UseCase'ler. Android bağımlılığı olmadığı için JVM üzerinde doğrudan test edilir.
  - `data/local/`: Room veritabanı (`tasks`, `task_notes`, `pending_operations`, `sync_metadata`). `v1 → v2` geçişinde `MIGRATION_1_2` yalnızca `tasks.dueDate` kolonunu ekler; `pending_operations` tablosuna dokunulmadığı için bekleyen işlemler korunur.
  - `data/sync/` & `data/remote/`: `WorkManager` + `SyncEngine` + Ktor istemcisi + `SingleFlightTokenRefresher`.
- **Veri Akışı:**
  1. Kullanıcı değişikliği **önce Room'a** (`tasks`/`task_notes` + `pending_operations`) tek transaction içinde yazılır.
  2. `WorkManagerSyncScheduler` ağ bağlantısı olduğunda `SyncWorker`'ı tetikler.
  3. `SyncEngine`, `POST /sync` yanıtındaki her işlemi (`applied`, `duplicate`, `conflict`, `rejected`) tek tek işler, ardından `GET /changes?cursor=` ile güncellemeleri Room'a yazar.
  4. `401` durumunda `Mutex` kullanan `SingleFlightTokenRefresher`, eşzamanlı isteklerde yalnızca tek bir `POST /auth/refresh` çağrısı üretir.

## 2. Tasarım Kararları
1. **Görev çevrimdışı değişiklikten sonra başka ekibe atanırsa:**
   - *Seçim:* Sunucu işlemi `rejected` (yetki ihlali) ve `reason` + güncel `task` ile reddeder; istemci görevi `Hata` rozetiyle ve nedeniyle kullanıcıya gösterir.
   - *Vazgeçilen seçenek:* Değişikliği sessizce düşürmek veya yeni ekibin üstüne yazmak.
   - *Risk:* Saha çalışanı yaptığı değişikliği yeni ekibe elle iletmek zorunda kalabilir; ancak yetkisiz güncelleme engellenir ve hiçbir işlem sessizce kaybolmaz.
2. **Gönderilmemiş değişiklik varken çıkış yapılıp başka kullanıcı oturum açarsa:**
   - *Seçim:* `pending_operations` tablosu `ownerUserId` ile ayrılır ve `sync_metadata` imleci kullanıcı bazlı (`changes_cursor_<userId>`) tutulur; önceki kullanıcının işlemleri silinmez, tekrar giriş yaptığında gönderilir.
   - *Vazgeçilen seçenek:* Çıkışta bekleyen kuyruğu temizlemek veya yeni kullanıcının token'ıyla göndermek.
   - *Risk:* Önceki kullanıcı tekrar giriş yapana kadar ilgili değişiklikler sunucuya ulaşmaz; ancak veri kaybı ve kullanıcılar arası yetki karışması önlenir.
3. **Telefonun saati yanlışsa:**
   - *Seçim:* Yerel işlem sıralamasında cihaz saati yerine artan yerel sıra numarası (`createdAtSeq`), sunucuda ise monotonic `updated_seq` ve `version` (optimistic concurrency) kullanılır.
   - *Vazgeçilen seçenek:* Last-Write-Wins (cihaz zaman damgasına göre çakışma çözümü).
   - *Risk:* Yerel sayaç sadece tek cihaz içi sırayı belirler; cihazlar arası gerçek saat bilgisi gerekirse sunucu zaman damgası referans alınmalıdır.

## 3. Otomatik Testler ve Değişmez Kurallar (1.000 Turlu Kaos Testi)
`SeededRandomChaosTest` sabit `seed = 20261231L` ile 2 istemci üzerinde 1.000 tur koşarak işlem sırası, `dropResponse` ve `failMidBatch` hatalarını karıştırır ve her turda şu değişmezleri doğrular:
1. Hiçbir `operationId` iki kez uygulanmaz (`appliedCountByOpId[id] == 1`).
2. Durum yalnız `ASSIGNED → STARTED → COMPLETED` ilerler; adım atlanmaz ve geri dönülmez.
3. Notu olmayan görev `COMPLETED` olamaz.
4. `COMPLETED` görevin önceliği değiştirilemez.
5. Kabul edilen tüm notlar korunur (append-only).

### Kasıtlı Hata Dalları
- `bug/skip-idempotency`: Sunucu idempotency kontrolü kaldırıldı → `FaultInjectionTest` (2 test) ve `SeededRandomChaosTest` yakaladı.
- `bug/allow-complete-without-note`: `TaskRules` not şartı kaldırıldı → `SyncEngineScenarioTest.startedTaskWithoutNotes_cannotBeCompleted` yakaladı.
- `bug/broken-single-flight-refresh`: `SingleFlightTokenRefresher` eski token kontrolü kaldırıldı → `SyncEngineScenarioTest.expiredToken_5ConcurrentRequests_singleRefreshCall` yakaladı.

## 4. Bilinen Eksikler
- `TokenStore` şu an `InMemoryTokenStore` olarak çalışıyor; uygulama kapatılıp açıldığında oturumun korunması için `EncryptedSharedPreferences` / Android Keystore tabanlı kalıcı uygulamaya geçilmesi planlandı.
- Çıkış (`Logout`) butonu ve bekleyen işlem onay diyaloğu UI'a eklenecektir.
- Backend JWT payload'ına `teamId` claim'i eklenene kadar istemci tarafında varsayılan ekip fallback'i kullanılmaktadır.
- Teslim veritabanı seed'ine 2 ekip ve 3 kullanıcı (2'si aynı ekipte, 1'i diğer ekipte) tamamlanmalıdır.