# Attendra avtomatik backup quraşdırması

Proqramdan əl ilə tam backup yaratmaq, endirmək və əvvəlcədən cari vəziyyəti qoruyaraq bərpa etmək üçün [BACKUP_RESTORE.md](BACKUP_RESTORE.md) sənədinə baxın. Bu əməliyyatlar ayrıca host worker istifadə edir; aşağıdakı gündəlik backup qaydaları ayrıca qalır.

Backup bölməsi Windows host-da işləyən planlı tapşırıqla birlikdə istifadə olunur. Skript hər gün ən çox bir uğurlu backup yaradır və 183 gündən köhnə tamamlanmış backup qovluqlarını yalnız yeni backup uğurla bitdikdən sonra silir.

Backup-a aşağıdakılar daxildir:

- `hic_backend` PostgreSQL bazası;
- `hic_isapi` PostgreSQL bazası;
- əməkdaşların üz şəkilləri;
- mövcuddursa `.env` faylının qorunan surəti.

## Bir dəfəlik quraşdırma

1. Docker işləyən Windows kompüterində mövcud Attendra layihə qovluğundakı **Backup.cmd** faylını açın. PowerShell-də həmin qovluqdan `.\Backup.cmd` əmri də keçərlidir. «Backup xidməti hazırdır» mesajı xidmətin tətbiqə cavab verdiyini bildirir.
2. **Parametrlər → Backup** bölməsində serverdəki qovluğun tam yolunu (məsələn, `C:\AttendraBackups`) yazıb yadda saxlayın. Serverin özündə səhifə localhost və ya 127.0.0.1 ünvanında 3000 və ya 3001 portunda açılıbsa, **Qovluq seç** düyməsi də işləyir.
3. **Backup yarat və endir** düyməsini basın. Tətbiq hazır ZIP-i endirir və serverdə seçilmiş qovluğa saxlayır. «Son backup» sahəsində yaradılma vaxtı və ZIP-in ölçüsü görünür.

Backup xidməti cari Windows istifadəçisinin Docker-ə və seçilmiş qovluğa girişindən istifadə edir. Gündəlik tapşırığın və ya qovluq seçicisinin qeydiyyatı üçün Windows əlavə hüquq tələb edə bilər.

Tapşırıq Windows istifadəçisi daxil olduqdan üç dəqiqə sonra və hər gün saat 04:00-da işə düşür. Docker gec açılarsa skript konteynerlərin hazır olmasını 10 dəqiqəyədək gözləyir. Həmin gün uğurlu backup artıq varsa ikinci surət yaradılmır.

Tapşırıqlar interaktiv Windows hesabına bağlıdır; istifadəçi hesabına giriş edilməmiş halda işləyən sistem xidməti deyil. Quraşdırmadan sonra Task Scheduler-də `Attendra Daily Backup` və `Attendra Backup Folder Picker` tapşırıqlarını yoxlayın. Birincini əl ilə başladaraq `Last Run Result = 0`, ikincini isə `Running` vəziyyətində təsdiqləmək olar. `backup-attendra.ps1` və quraşdırıcı `-ProjectRoot` verilməyəndə layihə yolunu öz yerləşdikləri `scripts` qovluğundan müəyyən edir; bu yol Windows PowerShell 5.1-də parametr bağlanmasından sonra hesablanır.

Quraşdırıcı əvvəlki qovluq seçici tapşırığının dayanmasını gözləyir və yeni köməkçinin lokal HTTP cavabını yoxlayır. Köməkçi 15 saniyə ərzində cavab verməzsə uğur mesajı əvəzinə aydın xəta göstərilir. Quraşdırıcı və qovluq seçicisi də Azərbaycan hərfləri üçün UTF-8 BOM ilə saxlanılır.

Tamamlanmış backup yalnız tarixli qovluq adına görə müəyyən edilmir: `SUCCESS` manifesti, iki PostgreSQL arxivinin `PGDMP` başlığı, `faces` qovluğu və manifestdəki ümumi fayl ölçüsü yoxlanılır. Əvvəlki manifest formatı dəstəklənir. Boş, yarımçıq, strukturu pozulmuş və ya əlavə naməlum faylları olan qovluqlar gündəlik backup-ı dayandırmır və avtomatik silinmir. Junction/simvolik keçid olan qovluqlar da silinmir. Eyni saniyəyə uyğun qovluq artıq varsa yeni boş ad seçilir; mövcud qovluq qorunur.

Bu struktur yoxlaması bazanın uğurla bərpa ediləcəyinə zəmanət vermir; bərpa ayrıca sınaq bazasında yoxlanmalıdır. Windows PowerShell 5.1-də Docker-in müvəqqəti xəta cavabı gözləməni dayandırmır: hər 30 saniyədən bir yenidən yoxlanır, 10 dəqiqə sonra hələ hazır deyilsə xəta statusu yazılır.

Skript Windows PowerShell 5.1 üçün **UTF-8 BOM** ilə saxlanılır; JSON faylları ayrıca UTF-8 kimi oxunur. Beləliklə Azərbaycan hərfli qovluq yolları və status mətnləri qorunur. Backup tarixləri ISO formatında saat qurşağı ilə yazılır. Tamamlanmış backup-dan sonra konteynerdəki müvəqqəti dump fayllarını silmək mümkün olmadıqda status `SUCCESS` qalır, mesajda xəbərdarlıq göstərilir; backup əməliyyatının öz xətası varsa təmizləmə həmin xətanı əvəz etmir.

## Əl ilə yoxlama

Planlı tapşırığı gözləmədən sınaq backup-u yaratmaq üçün:

```powershell
.\scripts\backup-attendra.ps1 -Force
```

Backup qovluğunda `.env` ola biləcəyi üçün həmin qovluğa yalnız səlahiyyətli istifadəçilərin girişinə icazə verin. `docker compose down -v` işlətməyin.

## Avtomatlaşdırılmış skript sınaqları

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/tests/backup-attendra.Tests.ps1
pwsh.exe -NoProfile -File scripts/tests/backup-attendra.Tests.ps1
```

Pester tələb olunmur. Sınaqlar yalnız `build/` altında müvəqqəti məlumatlardan və saxta Docker əmrlərindən istifadə edir; real bazaya və cihazlara qoşulmur. Junction sınaqları üçün həmin müvəqqəti qovluqda junction yaratmağa icazə olmalıdır.

Docker açıq olduqda real backup/bərpa mexanizmini ayrıca yoxlamaq üçün:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/tests/backup-attendra.Docker.Tests.ps1
pwsh.exe -NoProfile -File scripts/tests/backup-attendra.Docker.Tests.ps1
```

Bu sınaq `postgres:15-alpine` əsasında şəbəkəsiz, müvəqqəti konteyner yaradır. İki test bazasının backup-ını alır, ayrıca test bazalarına bərpa edir və məlumatları müqayisə edir; şəkil və `.env` əvəzinə saxta fayllardan istifadə olunur. Sonda yalnız sınağın yaratdığı konteyner və fayllar silinir. Mövcud Attendra konteynerlərinə, volume-lara, müştəri məlumatlarına və fiziki cihazlara müraciət edilmir.
