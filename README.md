# Mazda Gauges (Android Auto)

## Budowa APK
A) Android Studio: otwórz folder, Build > Build APK.
B) GitHub: wrzuć całą zawartość (także ukryty folder .github) do nowego repozytorium,
   zakładka Actions > APK > pobierz artefakt MazdaGauges-apk.

## Instalacja
1. W telefonie: Android Auto > O aplikacji > stuknij wersję 10x > Ustawienia dewelopera > Nieznane źródła.
2. Zainstaluj APK. Jeśli ikona nie pojawi się w aucie, zainstaluj przez KingInstaller.
3. Sparuj ELM327 (Bluetooth klasyczny, nie tylko BLE; PIN zwykle 1234 lub 0000).
4. Otwórz Mazda Gauges w telefonie: najpierw tryb demo, potem wyłącz demo i wybierz adapter.
   Po zmianie ustawień uruchom Android Auto ponownie.

## Ograniczenia
- "Akumulator" to napięcie mierzone przez adapter, nie procent naładowania.
- "~" przy mocy = szacunek z przepływu powietrza.
- Diesel: spalanie tylko, gdy ECU udostępnia PID 015E; moc tylko z PID 0162/0163.
- Zamknij inne aplikacje OBD (adapter obsługuje jedno połączenie).
