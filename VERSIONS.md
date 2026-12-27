# Версии Pura Запись

[Общая инструкция](README.md) · [Релизы на GitHub](https://github.com/Lapanthera161/pura-call-recorder/releases)

Выбери номер версии, чтобы открыть её исходники и инструкцию. У выпусков с готовым APK есть отдельная ссылка на загрузку. Архив **Code → Download ZIP** содержит исходники.

| Версия и ветка | Изменения | Установка |
| [1.6.0](single/README.md) | Метки SIM в каталоге, переход из пустого окна «Диктофона», синхронизация подписи в «Вызовах», подсказка о запуске и проверка обновлений. | Локальная проверка. Нужен Pura Start из того же комплекта. |
| --- | --- | --- |
| [1.5.1](https://github.com/Lapanthera161/pura-call-recorder/tree/v1.5.1) | Диагностика службы, локальная история событий и отчёт без номеров. Для запуска нужен новый Pura Start. | [Тестовый релиз](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.5.1) · [APK](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.1/Pura-1.5.1.apk) · [Pura Start](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.1/PuraStart-1.5.1-Windows-x64.zip) · [SHA-256](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.1/SHA256SUMS.txt) |
| [1.5.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.5.0) | Системные темы, записи по дням, переход из настроек и шторки, поиск по переданному номеру и запуск службы из Windows. | [Релиз](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.5.0) · [APK](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.0/Pura-1.5.0.apk) · [Pura Start](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.0/PuraStart-1.5.0-Windows-x64.zip) · [SHA-256](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.5.0/SHA256SUMS.txt) |
| [1.4.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.4.0) | Локальный каталог, восстановление после переименования и групповое удаление без повторного выбора файлов. | [Тестовый APK 1.4.0](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.4.0/Pura-1.4.0.apk), запуск по USB |
| [1.3.1](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.3.1) | Добавлены выбор контактов и отдельных номеров, режим «Нет в контактах» и настройки из звонилки. Таймер стартует даже при тишине в начале звонка. | [Тестовый APK 1.3.1](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.3.1/Pura-1.3.1.apk), запуск по USB |
| [1.3.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.3.0) | Появился режим «Все звонки». После ответа таймер запускается автоматически. Остановить запись можно штатной кнопкой. | Один APK из исходников, запуск по USB |
| [1.2.0-alpha1](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.2.0-alpha1) | Первая сборка с собственной службой. Для ручной записи достаточно одного APK. Отдельный Shizuku больше не нужен. | Один APK из исходников, запуск по USB |
| [1.1.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.1.0) | Добавлены запрос запуска Shizuku после загрузки и проверка готовности. На тестовой EMUI 16 после перезагрузки всё равно потребовался компьютер. | [APK 1.1.0](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.1.0/Pura-1.1.0.apk) + Shizuku · тестовый выпуск |
| [1.0.0](https://github.com/Lapanthera161/pura-call-recorder/tree/feature/versions/1.0.0) | Ручная запись штатной кнопкой Huawei, таймер, поиск, плеер и отправка выбранных файлов. Нужен отдельный Shizuku. | [APK 1.0.0](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v1.0.0/Pura-1.0.0.apk) + Shizuku |

## Как устроен проект

- **1.2.0-alpha1, 1.3.0, 1.3.1 и 1.4.0** — манифест, экран подключения и встроенная служба находятся в `single/`. Для сборки используй `single/Build.ps1`. В этих ветках корневой `Build.ps1` собирает прежний вариант с Shizuku.
- **1.0.0 и 1.1.0** — для сборки используй корневой `Build.ps1`. Настройка отдельного Shizuku описана в соответствующей ветке.
- В каждой ветке `TEST.md` содержит проверки для её исходников. [Протокол испытаний 1.4.0](https://github.com/Lapanthera161/pura-call-recorder/blob/feature/versions/1.4.0/TEST.md) включает наблюдения по предыдущим сборкам.

## Перед обновлением

Сохрани важные записи отдельно. Android проверяет подпись при обновлении. Самостоятельно подписанная сборка с другим ключом не установится поверх авторской. При удалении приложения можно потерять его настройки и локальные названия записей.

После обновления версии со встроенной службой запусти её снова через ADB. На проверенном устройстве переход с 1.3.1 на 1.4.0 сохранил выбранный режим. Перед следующим звонком проверь, включена ли автозапись.
