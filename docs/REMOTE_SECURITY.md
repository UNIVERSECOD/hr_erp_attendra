# Lokal və uzaq giriş təhlükəsizliyi — 9 noyabr 2026

Bu dəyişikliklər mənbə koduna tətbiq olunub və ayrıca sintetik mühitdə yoxlanıb. Mövcud müştəri quraşdırması, real `.env`, bazalar və fiziki terminallar dəyişdirilməyib. Əvvəlki quraşdırıcı və image arxivləri bu dəyişiklikləri avtomatik ehtiva etmir.

## Cihaz əlavə etmək

Mövcud **Cihaz əlavə et** düyməsi saxlanır. Ayrı təsdiq, gözləmə mərhələsi və əlavə test düyməsi yoxdur. Saxlayarkən backend tenant/ərazi sahiblik qaydasını və IP/port icazəsini yoxlayır. ISAPI ünvanı yenidən yoxlayır, cihaz məlumatını yalnız oxuyan sorğu ilə giriş məlumatlarını sınayır. Yalnız düzgün cihaz cavabından sonra qeydiyyat saxlanır və Onlayn göstərilir. Şifrə/bağlantı səhvində səbəb göstərilir; mövcud qeydiyyatın məlumatları dəyişdirilmir. Sonradan oflayn olmuş cihazlar silinmir.

- IP və port sahələri birlikdə işləyir; IPv4 və mötərizəli IPv6 dəstəklənir. IPv6 saxlanma uzunluğu ISAPI V6 ilə artırılır.
- DNS adı, URL yolu, istifadəçi məlumatlı URL, loopback/link-local/multicast ünvanları və alternativ rəqəm yazılışları qəbul edilmir. Yönləndirmə ilə başqa hədəfə çıxış mövcud Digest müştərisində bağlıdır.
- Cihaz konfiqurasiyasını əlavə/dəyiş/sil, başlat/dayandır, ərazi/qapı təyin etmə və tarixçə sinxronu yalnız `HEAD_OFFICE_HR` üçündür. Əməkdaş məlumatı, davamiyyət, hesabat və mövcud ayrıca HR hesabı yaratma axını saxlanır.
- Forma IP/port və tələb olunan sahə xətalarını həmin sahənin yanında göstərir. Cihaz yaradılıb sonrakı qapı/ərazi əməliyyatı uğursuz olarsa təkrar cəhd həmin qeydiyyatı redaktə edir.

### Ünvan qaydaları

Host administratoru quraşdırmanın mühit dəyişənlərində icazəli hədəfləri verir. Bunlar adi HR interfeysindən dəyişdirilmir və hər cihaz üçün ayrıca təsdiq sayılmır.

```dotenv
# Nümunə: tenant 1, ərazi 2 və 3. ID-ləri real quraşdırmaya uyğunlaşdırın.
DEVICES_ALLOWED_TARGETS=1/2=10.50.2.10:80;1/3=10.50.3.10:8080
ISAPI_ALLOWED_TARGETS=10.50.2.10:80,10.50.3.10:8080
```

Ərazi təyin edilməmiş cihaz üçün `1/none=IP:port` yazılır. Backend və ISAPI qaydaları birlikdə yenilənib servislər yenidən başladılmalıdır. Boş qayda yalnız mövcud qeydiyyatları öz əvvəlki ərazisində qoruyan keçid rejimidir; yeni ünvan əlavə etmir. Açıq siyahı veriləndə yalnız həmin siyahı işləyir — köhnə qeydiyyat siyahını keçə bilmir. Tam siyahını verməzdən əvvəl bütün mövcud terminal hədəflərini daxil edin. Ünvan qaydası şəbəkə firewall-ının əvəzi deyil.

Windows native quraşdırmasında eyni dəyərlər `native.json` daxilində `deviceAllowedTargets` və `isapiAllowedTargets` sahələri ilə verilə bilər. `native.json` real şifrələr saxlayır; bu faylı Git-ə və çata göndərməyin.

## HR şifrəsi və sessiya

- Brauzer JWT-ni `localStorage`-da saxlamır. Giriş `HttpOnly`, `SameSite=Strict`, `/api` yoluna məhdud cookie yaradır. CSRF dəyəri yalnız yaddaşda qalır; dəyişdirici cookie sorğularında server onu yoxlayır.
- HTTPS quraşdırmada `APP_SESSION_SECURE=true` məcburidir. Lokal HTTP yalnız loopback üçündür. Standart yeni sessiya 30 dəqiqədir; `JWT_EXPIRATION_MS` ilə idarə olunur.
- V048 mövcud sessiya versiyalarını artırır: upgrade-dən sonra bir dəfə yenidən giriş tələb olunur. Hesablar, rollar və şifrə hash-ləri saxlanır.
- Çıxış server cavabını gözləyir və həmin hesabın bütün access/refresh sessiyalarını ləğv edir. Serverə çatmaq mümkün deyilsə UI çıxışın uğurlu olduğunu göstərmir. Şifrə dəyişməsi də bütün əvvəlki sessiyaları ləğv edir.
- Mövcud BCrypt şifrə saxlanması, giriş cəhdlərinin IP limiti, tenant yoxlamaları və rol iyerarxiyası saxlanır. Giriş, məlum hesab üçün səhv şifrə və sessiya ləğvi audit jurnalına şifrəsiz/token-siz yazılır.
- Mövcud bearer API inteqrasiyaları saxlanır. `/auth/me` və `/auth/verify` cookie ilə də işləyir. Ayrı HR hesabı yaratmaq dəyişmir; yeni ərazi üzrə HR məlumat səlahiyyəti modeli və tətbiqdaxili MFA bu dəyişiklikdə əlavə olunmur.

## Cihaz şifrələri və backup

ISAPI şifrələri AES-256-GCM ilə saxlanır. Backend-in əvvəlki şifrələnmiş nüsxəsi də `.env`-dəki köhnə açardan ayrı yeni açara keçirilir. V047/ISAPI V5 sütunları genişləndirir; startup keçidi hər bazada tranzaksiya daxilində köhnə dəyəri açır, yeni formatda saxlayır və mövcud ciphertext-i doğrulayır. Cihaz parolu dəyişmir. Curl prosesinin command-line arqumentində şifrə yoxdur.

Yeni açar standart olaraq `runtime/device-credential-key` faylındadır. Backend və ISAPI eyni davamlı runtime qovluğunu istifadə edir. POSIX-də fayl 0600, Windows-da yaradan hesab üçün məhdud ACL ilə yaradılır. Hər iki servis eyni səlahiyyətli hesabla oxumalıdır. Docker Compose runtime mount-u hər iki servisdə var.

**Açarı ayrıca qorunan, şifrələnmiş yerdə saxlayın.** Adi DB/konfiqurasiya backup-ına açarın özü daxil edilmir. Yeni backup manifesti yalnız açar faylının SHA-256 izini saxlayır; yanlış və ya olmayan açarla bərpa mövcud bazanı dəyişmədən rədd edilir. Eyni hostda bərpa runtime açarını saxlayır. Başqa hosta köçürüləndə əvvəlcə orijinal açar düzgün servis icazələri ilə ayrıca bərpa olunmalıdır. Açarın byte-larını, o cümlədən sonluqlarını dəyişməyin. Orijinal açar itərsə yeni ciphertext açıla bilməz.

Köhnə backup-lar öz əvvəlki açıq/şifrələnmiş məzmununu saxlayır; bu dəyişiklik onları geriyə dönük qorumur. Yeni formatlı bazanı köhnə proqram versiyası ilə açmayın. Geri dönüş üçün upgrade-dən əvvəl yoxlanmış DB/foto/konfiqurasiya snapshot-ı və uyğun proqram versiyası saxlanmalıdır. Ümumi HR/biometrik backup məzmunu ayrıca tam arxiv şifrələməsi və məhdud giriş tələb edir.

## Uzaqdan qoşulma

Hazırda domen/VPN verilmədiyi üçün real uzaq giriş aktivləşdirilməyib. Standart Compose frontend və yeni native Caddy konfiqurasiyası yalnız localhost-a qulaq asır; backend, ISAPI və PostgreSQL də birbaşa internetə açılmır. Əvvəlki LAN HTTP girişindən istifadə edən quraşdırma upgrade-dən əvvəl HTTPS/VPN yolunu hazırlamalıdır.

1. Hostda MFA tələb edən VPN qurun; HR yalnız Attendra HTTPS ünvanına, server isə yalnız terminal IP/portlarına çatsın. Terminal VLAN/VPN-dən serverin idarəetmə və database portlarına keçid açmayın.
2. Etibarlı domen sertifikatı və açarını hostun ayrıca qorunan qovluğunda `cert.pem`/`key.pem` kimi saxlayın.
3. `ATTENDRA_DOMAIN`, `ATTENDRA_VPN_IP` (hostun VPN interfeysi), `ATTENDRA_TLS_DIR` verin. `docker-compose.remote.yml` HTTPS gateway, Secure cookie və dəqiq CORS origin əlavə edir.

```powershell
docker compose -f docker-compose.yml -f docker-compose.remote.yml config --quiet
docker compose -f docker-compose.yml -f docker-compose.remote.yml up -d --build
```

Windows native üçün ayrıca TLS reverse proxy yalnız VPN interfeysində dinləyib lokal web portuna yönəlməlidir. `native.json`-da `httpsOrigin` (`https://attendra.example` kimi) Secure cookie və CORS-u uyğunlaşdırır. Sertifikat, VPN MFA və firewall hər real hostda ayrıca yoxlanmalıdır. Proqram bu xarici sistemləri avtomatik yaratmır. Terminalın HTTP/Digest, həmçinin mövcud legacy Basic idxal fallback-ı yalnız etibarlı LAN/VPN daxilində istifadə edilməlidir.

Nginx və native Caddy CSP, frame və MIME qoruma başlıqları verir. Vite 6.4.5 [rəsmi təhlükəsizlik düzəlişinə](https://github.com/vitejs/vite/security/advisories/GHSA-8g5g-mxqh-grgj) yenilənib. Sessiya, allowlist və açarın məlumatdan ayrılması yanaşmaları [OWASP Session Management](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html), [SSRF Prevention](https://cheatsheetseries.owasp.org/cheatsheets/Server_Side_Request_Forgery_Prevention_Cheat_Sheet.html) və [Cryptographic Storage](https://cheatsheetseries.owasp.org/cheatsheets/Cryptographic_Storage_Cheat_Sheet.html) mənbələrinə uyğun seçilib.

## Yoxlama nəticələri

- Backend: 629 test və Maven package keçdi. ISAPI: 42 Maven testi/package və Gradle offline test keçdi.
- Frontend: təmiz `npm ci`, 64 test, lint və production build keçdi. Rəsmi registry-yə cari npm audit: 0 məlum zəiflik qeydi.
- PowerShell: 36 backup-operation və 70 backup assertion keçdi; yanlış/itmiş açarın bərpadan əvvəl rəddi daxildir.
- Ayrı PostgreSQL-də fresh startup, V047/V048 və ISAPI V5/V6, açıq/legacy şifrələrin keçidi, yeni açarla açılması, yanlış açarın rəddi və istifadəçi hash/rol/tenant saxlanması yoxlandı. Hər iki real `pg_dump` yeni izolyasiya olunmuş bazalara `pg_restore` edildi; həmin bazalarla tətbiqlər yenidən başladı.
- Əsas və bərpa olunmuş fixture-də eyni 24 HTTP şərti ayrı-ayrılıqda keçdi. Əlavə 19 HTTP yoxlaması ayrıca HR hesabı, normal oxuma, qeyri-inzibatçı cihaz yazılarının 403 rəddi, şifrə dəyişməsi və əvvəlki access/refresh sessiyalarının ləğvini əhatə etdi.
- Brauzerdə giriş/refresh/çıxış, 11 əsas səhifəyə keçid və mövcud cihaz formasında qadağan IP-nin sahə yanında xətası yoxlandı. Son native Caddy ilə served build-də CSP vardı və son brauzer console-da error/warn yox idi. Testdəki cihazlar deaktiv sintetik qeydlərdir, real terminal deyil.
- Native və uzaq TLS Caddy konfiqurasiyaları ayrıca yoxlandı; TLS üçün yalnız müvəqqəti sintetik sertifikat istifadə edildi. Docker executable/daemon bu sessiyada əlçatan olmadığından Compose build/up/ps və real konteyner yoxlaması aparılmadı. Yeni Windows Setup EXE-si hazırlanmadı. Fiziki terminal, real VPN/MFA, firewall və real sertifikat yoxlanmadı.

Bu nəticələr bütün mümkün kiberhücumlara qarşı zəmanət deyil. İşləyən hostun administrator/root səlahiyyəti ələ keçirilərsə prosesin istifadə etdiyi açara və terminal bağlantısına çatmaq mümkündür; bunu yalnız tətbiq daxilində şifrələmə həll etmir. Java/OS/container asılılıqları üçün tam cari CVE skanı və ayrıca penetrasiya testi bu yoxlamanın əhatəsində deyil.
