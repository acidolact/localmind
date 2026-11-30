# Сборка на GitHub

Запуск: push в `main`, `task/**`, `check/**` или вручную. `CI` проверяет код и тесты, `Android` собирает APK.
APK: вкладка Actions, запуск Android, раздел Artifacts, `Mind-Android-<коммит>` (хранится 2 дня).

## Постоянный ключ подписи
Без него каждая сборка подписана временным ключом и не ставится поверх прежней. Создать один раз на своем компьютере:

```
keytool -genkeypair -keystore mind-ci.p12 -storetype PKCS12 -alias mind -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Mind"
base64 -i mind-ci.p12 | pbcopy
```

В репозитории: Settings, Secrets and variables, Actions. Секрет `MIND_ANDROID_CI_KEYSTORE_BASE64` это
содержимое из буфера, `MIND_ANDROID_CI_KEYSTORE_PASSWORD` это пароль. Имя ключа `mind` не менять.
Файл и пароль хранить в менеджере паролей, в репозиторий и чаты не класть.
