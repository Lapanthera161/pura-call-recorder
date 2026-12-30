# Версии Pura Запись

**2.1.0 · сборка 2103 · локальная проверка**. Русский и английский в Pura и Pura Start. Автоматический выбор по системе и независимое переключение через глобус на телефоне и компьютере. Мастер объединяет запросы, открывает специальные возможности и учитывает частичные отказы. Сопряжение по Wi-Fi с подтверждением без перепечатывания кода, повторное включение по сохранённому ключу и расширенные отчёты на телефоне и ПК. [Карта](single/README.md#карта-изменений-сборки-2103) · [Проверки](TEST.md#сборка-2103).

**2.1.0 · сборка 2102 · кандидат для проверки**. Мастер первого входа запрашивает выбранные разрешения, подключает функции и показывает результат. При обычном обновлении мастер доступен в настройках. Автоматический показ предназначен для новых пунктов. Включает контроль разговора из 2101. [Карта](single/README.md#карта-изменений-сборки-2102) · [Проверки](TEST.md#сборка-2102).

**2.1.0 · сборка 2101 · локальная проверка**. Служба самостоятельно проверяет состояние разговора при задержке ответов Pura. В диагностике видны причина остановки, задержки и длительность сохранённого звука. Для этой сборки подготовлен отдельный Pura Start. [Карта](single/README.md#карта-изменений-сборки-2101) · [Проверки](TEST.md#сборка-2101).

**[2.1.0 · сборка 2100 · Pre-release](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v2.1.0)**. Pura Start для Windows и восстановление по доверенному Wi-Fi сначала проверяют `setsid`. Если проверка не проходит, используется `nohup`. Способ запуска виден в диагностике, событиях и скопированном отчёте. [Карта](single/README.md#карта-изменений-сборки-2100) · [Проверки](TEST.md#сборка-2100).

**[2.0.0 · сборка 2000 · стабильная версия](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v2.0.0)** — каталог на главной, меню с четырьмя точками, экран «О приложении» и поиск по обеим формам номера. Удерживай запись → «Сведения» → «Все записи номера». Никаких изменений в контактах и журнале Huawei. [Инструкция](docs/Pura-2.0.0-Setup-RU.pdf) · [Экран](README.md#главный-экран-20) · [Карта](single/README.md) · [Проверки](TEST.md).

**[1.9.0 · сборка 1905 · Pre-release](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.9.0)** — плеер с волной и метками, сохранение фрагмента, отметка подтверждённой конференции, независимые проверки записи и обновление таймера, диагностика задержек, общие настройки переходов. В подсказке описан случай, когда Huawei не показывает ▶ при наборе через 8. Формат имён файлов сохранён. [Инструкция](docs/Pura-1.9.0-Setup-RU.pdf) · [Карта](single/README.md) · [Проверки](TEST.md).

**1.9.0 · сборка 1903 · локальная проверка** — общий раздел «Переходы из вызовов», две независимые настройки, состояние доступа к папке и пояснение о специальных возможностях. Сохранены изменения 1902. [Инструкция со снимками, стр. 8](docs/Pura-1.9.0-Setup-RU.pdf) · [Карта кода](single/README.md) · [Проверки](TEST.md).

**1.9.0 · сборка 1902 · локальная проверка** — задержка обновления таймера больше не блокирует контроль активного разговора. В диагностике и копируемом отчёте раздельно показаны задержки звонилки и интервалы между проверками записи. [Карта кода](single/README.md) · [Проверки](TEST.md).

**1.9.0 · сборка 1901 · локальная проверка** — значок конференции без списка участников, отдельный плеер по нажатию на название, волна, теги, скорость, пропуск пауз и сохранение фрагмента в отдельный M4A. Плеер в строке сохранён. Переход по ▶ из журнала дожидается отложенного начала звука в пределах трёх секунд. [Карта кода](single/README.md) · [Проверки](TEST.md).

**[1.8.0 · сборка 1803](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.8.0)** — два независимых перехода из «Вызовов». Кнопка ▶ продолжает выбранную запись, четыре точки открывают список без звука. Настройки доступа собраны в одном месте. Для ранее проверенного оригинала плеер может открыться до окончания проверки остальных файлов. [Карта кода](single/README.md) · [Проверки](TEST.md).

**1.7.0 · сборка 1701** — [задача восстановления](single/src/WifiRecovery.java) запрашивает ускорение при загрузке, при отказе сохраняет обычную очередь и откладывает подключение во время звонка. Новых разрешений нет. На C10 служба запустилась без карточки в недавних примерно за пять секунд после получения адреса Wi-Fi. Проверены таймер и оба голоса без USB. Pura Start собран под обновлённый APK. См. [проверки](TEST.md) и [карту кода](single/README.md). [Релиз](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.7.0) · [Инструкция](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.7.0/Pura-1.7.0-Setup-RU.pdf).

**1.7.0 · 1700 · внутренняя проверка** — [единые настройки](single/src/SettingsHub.java), [восстановление по Wi-Fi](single/src/WifiRecovery.java), [мастер для Windows](windows/PuraStart.cs) и [результаты](TEST.md). Отдельная кнопка последней записи убрана. На Pura 90s Pro Max с EMUI 16 (C10) проверены автозапуск при загрузке в доверенной сети и восстановление после более позднего включения Wi-Fi. Ручная запись обоих голосов работала после перезагрузки, а также после удаления Pura из недавних и оптимизации Huawei при выключенном Wi-Fi и отключённом USB. В Pura Start добавлены светлая и тёмная темы, таймер и отдельная карточка кода. Выпуск не опубликован.

**1.6.2 · сборка 1621** — необязательные значки входящих и исходящих звонков в «Моих записях». Для них нужен отдельный доступ к журналу вызовов. Устанавливается поверх сборки 1620, после обновления требуется соответствующий Pura Start.

**Архив · 1.6.2** — [карта исходников](single/README.md) и [результаты проверок](TEST.md). Ограниченное ожидание готовности при старте, проверка таймера, причины остановки в диагностике, показ и поиск имён по желанию. Pura Start 1.6.2 собирается в ZIP без вложенной папки. В таблице ниже перечислены опубликованные версии.

[Общая инструкция](README.md) · [Релизы на GitHub](https://github.com/Lapanthera161/pura-call-recorder/releases)

Выбери номер версии, чтобы открыть её исходники и инструкцию. У выпусков с готовым APK есть отдельная ссылка на загрузку. Архив **Code → Download ZIP** содержит исходники.

**[Pura Start 1.6.1 для Windows](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/pura-start-1.6.1)** предупреждает о сетевом режиме USB (RNDIS) и подсказывает, как отменить подключение к Huawei PC Manager. Подходит для опубликованных APK 1.6.0, 1.5.1, 1.5.0 и 1.4.0. [Исходники помощника](https://github.com/Lapanthera161/pura-call-recorder/tree/pura-start-1.6.1/windows) · [Проверка на Huawei](TEST.md#pura-start-161).

| Версия и исходники | Изменения | Установка |
| --- | --- | --- |
| [1.6.0](https://github.com/Lapanthera161/pura-call-recorder/tree/v1.6.0) | Метки SIM в каталоге, переход из пустого окна «Диктофона», синхронизация с «Вызовами», подсказка о запуске и проверка обновлений. | [Релиз](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.6.0) · [APK](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.6.0/Pura-1.6.0.apk) · [Pura Start 1.6.1](https://github.com/Lapanthera161/pura-call-recorder/releases/download/pura-start-1.6.1/PuraStart-1.6.1-Windows-x64.zip) · [SHA-256 APK](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.6.0/SHA256SUMS.txt) · [SHA-256 Windows](https://github.com/Lapanthera161/pura-call-recorder/releases/download/pura-start-1.6.1/SHA256SUMS.txt) |
| [1.5.1](https://github.com/Lapanthera161/pura-call-recorder/tree/v1.5.1) | Диагностика службы, локальная история событий и отчёт без номеров. Для запуска нужен новый Pura Start. | [Тестовый релиз](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.5.1) · [APK](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.1/Pura-1.5.1.apk) · [Pura Start](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.1/PuraStart-1.5.1-Windows-x64.zip) · [SHA-256](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.1/SHA256SUMS.txt) |
| [1.5.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.5.0) | Системные темы, записи по дням, переход из настроек и шторки, поиск по переданному номеру и запуск службы из Windows. | [Релиз](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.5.0) · [APK](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.0/Pura-1.5.0.apk) · [Pura Start](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.0/PuraStart-1.5.0-Windows-x64.zip) · [SHA-256](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.0/SHA256SUMS.txt) |
| [1.4.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.4.0) | Локальный каталог, восстановление после переименования и групповое удаление без повторного выбора файлов. | [Тестовый APK 1.4.0](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.4.0/Pura-1.4.0.apk), запуск по USB |
| [1.3.1](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.3.1) | Добавлены выбор контактов и отдельных номеров, режим «Нет в контактах» и настройки из звонилки. Таймер стартует даже при тишине в начале звонка. | [Тестовый APK 1.3.1](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.3.1/Pura-1.3.1.apk), запуск по USB |
| [1.3.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.3.0) | Появился режим «Все звонки». После ответа таймер запускается автоматически. Остановить запись можно штатной кнопкой. | Один APK из исходников, запуск по USB |
| [1.2.0-alpha1](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.2.0-alpha1) | Первая сборка с собственной службой. Для ручной записи достаточно одного APK. Отдельный Shizuku больше не нужен. | Один APK из исходников, запуск по USB |
| [1.1.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.1.0) | Добавлены запрос запуска Shizuku после загрузки и проверка готовности. На тестовой EMUI 16 после перезагрузки всё равно потребовался компьютер. | [APK 1.1.0](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.1.0/Pura-1.1.0.apk) + Shizuku · тестовый выпуск |
| [1.0.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.0.0) | Ручная запись штатной кнопкой Huawei, таймер, поиск, плеер и отправка выбранных файлов. Нужен отдельный Shizuku. | [APK 1.0.0](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.0.0/Pura-1.0.0.apk) + Shizuku |

## Как устроен проект

- [Проверка RNDIS](windows/PuraStart.cs) · [Подсказка про Huawei PC Manager](README.md#pura-start-для-windows) · [Сценарии проверки](TEST.md#подсказка-при-rndis).
- **С 1.2.0-alpha1** — манифест, экран подключения и встроенная служба находятся в `single/`. Для сборки используй `single/Build.ps1`. В исходниках этих версий корневой `Build.ps1` собирает прежний вариант с Shizuku.
- **1.0.0 и 1.1.0** — для сборки используй корневой `Build.ps1`. Настройка отдельного Shizuku описана в соответствующей ветке.
- [Карта проекта 1.6.0](https://github.com/Lapanthera161/pura-call-recorder/blob/v1.6.0/single/README.md) и [результаты проверок](https://github.com/Lapanthera161/pura-call-recorder/blob/v1.6.0/TEST.md). Исходный комплект Android и Windows 1.6.0 доступен по тегу [v1.6.0](https://github.com/Lapanthera161/pura-call-recorder/tree/v1.6.0).

## Перед обновлением

Сохрани важные записи отдельно. Android проверяет подпись при обновлении. Самостоятельно подписанная сборка с другим ключом не установится поверх авторской. При удалении приложения можно потерять его настройки и локальные названия записей.

После обновления запусти встроенную службу через Pura Start 1.6.1 или через ADB. На проверенном устройстве при обновлении с 1.5.1 до 1.6.0 сохранился режим «Все звонки». Перед следующим звонком проверь режим в Pura.
