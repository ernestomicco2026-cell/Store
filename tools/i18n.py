#!/usr/bin/env python3
"""Genera app/res/values*/strings.xml con i testi dello Store in 8 lingue.
Ogni voce: chiave -> (it, en, es, de, pt, fr, tr, pl). L'inglese e' la lingua di riserva (cartella values/).
Uso: python3 tools/i18n.py   (lo lancia anche build.sh)
"""
import os
from xml.sax.saxutils import escape

LANGS = ["it", "en", "es", "de", "pt", "fr", "tr", "pl"]

S = {
    "app_name": ("Store",) * 8,
    "apps_count": ("%1$d app", "%1$d apps", "%1$d apps", "%1$d Apps", "%1$d apps", "%1$d applis", "%1$d uygulama", "%1$d aplikacji"),
    "updates_count": ("%1$d da aggiornare", "%1$d to update", "%1$d por actualizar", "%1$d zu aktualisieren", "%1$d por atualizar", "%1$d à mettre à jour", "%1$d güncelleme", "%1$d do aktualizacji"),
    "loading": ("Caricamento…", "Loading…", "Cargando…", "Wird geladen…", "A carregar…", "Chargement…", "Yükleniyor…", "Ładowanie…"),
    "not_mg4": ("Questo dispositivo non è un'infotainment MG4", "This device isn't an MG4 infotainment", "Este dispositivo no es un infoentretenimiento MG4", "Dieses Gerät ist kein MG4-Infotainment", "Este dispositivo não é um infoentretenimento MG4", "Cet appareil n'est pas un infodivertissement MG4", "Bu cihaz bir MG4 bilgi-eğlence sistemi değil", "To urządzenie nie jest systemem multimedialnym MG4"),
    "not_mg4_sub": ("Lo store funziona solo sull'auto.", "The store only works in the car.", "La tienda solo funciona en el coche.", "Der Store funktioniert nur im Auto.", "A loja só funciona no carro.", "La boutique ne fonctionne que dans la voiture.", "Mağaza yalnızca araçta çalışır.", "Sklep działa tylko w samochodzie."),
    "blocked": ("Questa auto non è abilitata allo store", "This car isn't enabled for the store", "Este coche no está habilitado para la tienda", "Dieses Auto ist für den Store nicht freigeschaltet", "Este carro não está ativado para a loja", "Cette voiture n'est pas autorisée sur la boutique", "Bu araç mağaza için etkin değil", "Ten samochód nie ma dostępu do sklepu"),
    "offline": ("Nessuna connessione", "No connection", "Sin conexión", "Keine Verbindung", "Sem ligação", "Pas de connexion", "Bağlantı yok", "Brak połączenia"),
    "offline_sub": ("L'auto non è collegata a internet. Lo store riprova da solo appena torna la rete.", "The car isn't connected to the internet. The store tries again by itself as soon as the network is back.", "El coche no está conectado a internet. La tienda lo vuelve a intentar sola en cuanto vuelve la red.", "Das Auto ist nicht mit dem Internet verbunden. Der Store versucht es automatisch erneut, sobald das Netz wieder da ist.", "O carro não está ligado à internet. A loja tenta de novo sozinha assim que a rede voltar.", "La voiture n'est pas connectée à internet. La boutique réessaie toute seule dès que le réseau revient.", "Araç internete bağlı değil. Ağ geri gelir gelmez mağaza kendiliğinden yeniden dener.", "Samochód nie ma połączenia z internetem. Sklep spróbuje ponownie sam, gdy tylko wróci sieć."),
    "error": ("Lo store non risponde", "The store isn't responding", "La tienda no responde", "Der Store antwortet nicht", "A loja não responde", "La boutique ne répond pas", "Mağaza yanıt vermiyor", "Sklep nie odpowiada"),
    "error_sub": ("Riprova tra qualche minuto.", "Try again in a few minutes.", "Inténtalo de nuevo en unos minutos.", "Versuche es in ein paar Minuten erneut.", "Tenta novamente daqui a alguns minutos.", "Réessayez dans quelques minutes.", "Birkaç dakika sonra tekrar deneyin.", "Spróbuj ponownie za kilka minut."),
    "empty": ("Nessuna app disponibile per questa auto", "No apps available for this car", "No hay apps disponibles para este coche", "Keine Apps für dieses Auto verfügbar", "Nenhuma app disponível para este carro", "Aucune appli disponible pour cette voiture", "Bu araç için uygulama yok", "Brak aplikacji dla tego samochodu"),
    "retry": ("Riprova", "Try again", "Reintentar", "Erneut versuchen", "Tentar novamente", "Réessayer", "Tekrar dene", "Spróbuj ponownie"),
    "install": ("Installa", "Install", "Instalar", "Installieren", "Instalar", "Installer", "Yükle", "Zainstaluj"),
    "update": ("Aggiorna", "Update", "Actualizar", "Aktualisieren", "Atualizar", "Mettre à jour", "Güncelle", "Aktualizuj"),
    "installed": ("Installata", "Installed", "Instalada", "Installiert", "Instalada", "Installée", "Yüklü", "Zainstalowana"),
    "installing": ("Installazione…", "Installing…", "Instalando…", "Wird installiert…", "A instalar…", "Installation…", "Yükleniyor…", "Instalowanie…"),
    "failed": ("Installazione non riuscita", "Installation failed", "La instalación falló", "Installation fehlgeschlagen", "A instalação falhou", "Échec de l'installation", "Yükleme başarısız", "Instalacja nie powiodła się"),
    "confirm_needed": ("Conferma l'installazione sullo schermo", "Confirm the installation on screen", "Confirma la instalación en pantalla", "Bestätige die Installation auf dem Bildschirm", "Confirma a instalação no ecrã", "Confirmez l'installation à l'écran", "Yüklemeyi ekranda onaylayın", "Potwierdź instalację na ekranie"),
    "version": ("Versione %1$s", "Version %1$s", "Versión %1$s", "Version %1$s", "Versão %1$s", "Version %1$s", "Sürüm %1$s", "Wersja %1$s"),
    "installed_ver": ("Sull'auto: %1$s", "In the car: %1$s", "En el coche: %1$s", "Im Auto: %1$s", "No carro: %1$s", "Dans la voiture : %1$s", "Araçta: %1$s", "W samochodzie: %1$s"),
    "size_mb": ("%1$s MB",) * 5 + ("%1$s Mo", "%1$s MB", "%1$s MB"),
    "whats_new": ("Novità", "What's new", "Novedades", "Neuigkeiten", "Novidades", "Nouveautés", "Yenilikler", "Nowości"),
    "no_notes": ("Nessuna nota per questa versione.", "No notes for this version.", "No hay notas para esta versión.", "Keine Hinweise zu dieser Version.", "Sem notas para esta versão.", "Aucune note pour cette version.", "Bu sürüm için not yok.", "Brak informacji o tej wersji."),
    "open": ("Apri", "Open", "Abrir", "Öffnen", "Abrir", "Ouvrir", "Aç", "Otwórz"),
    "close": ("Chiudi", "Close", "Cerrar", "Schließen", "Fechar", "Fermer", "Kapat", "Zamknij"),
    "settings": ("Impostazioni", "Settings", "Ajustes", "Einstellungen", "Definições", "Paramètres", "Ayarlar", "Ustawienia"),
    "language": ("Lingua", "Language", "Idioma", "Sprache", "Idioma", "Langue", "Dil", "Język"),
    "lang_auto": ("Come l'auto", "Same as car", "Como el coche", "Wie das Auto", "Como o carro", "Comme la voiture", "Araçla aynı", "Jak w samochodzie"),
    "theme": ("Tema", "Theme", "Tema", "Design", "Tema", "Thème", "Tema", "Motyw"),
    "theme_auto": ("Come il launcher", "Same as launcher", "Como el launcher", "Wie der Launcher", "Como o launcher", "Comme le launcher", "Launcher ile aynı", "Jak launcher"),
    "theme_day": ("Giorno", "Day", "Día", "Tag", "Dia", "Jour", "Gündüz", "Dzień"),
    "theme_night": ("Notte", "Night", "Noche", "Nacht", "Noite", "Nuit", "Gece", "Noc"),
    "unknown_fw": ("Software non riconosciuto", "Unknown software", "Software no reconocido", "Software nicht erkannt", "Software não reconhecido", "Logiciel non reconnu", "Yazılım tanınmadı", "Nieznane oprogramowanie"),
    "updates_available": ("Aggiornamenti disponibili: %1$d", "Updates available: %1$d", "Actualizaciones disponibles: %1$d", "Verfügbare Updates: %1$d", "Atualizações disponíveis: %1$d", "Mises à jour disponibles : %1$d", "Mevcut güncellemeler: %1$d", "Dostępne aktualizacje: %1$d"),
    "update_all": ("Aggiorna tutto", "Update all", "Actualizar todo", "Alle aktualisieren", "Atualizar tudo", "Tout mettre à jour", "Tümünü güncelle", "Aktualizuj wszystko"),
    "notif_channel": ("Aggiornamenti delle app", "App updates", "Actualizaciones de apps", "App-Updates", "Atualizações de apps", "Mises à jour des applis", "Uygulama güncellemeleri", "Aktualizacje aplikacji"),
    "uninstall": ("Disinstalla", "Uninstall", "Desinstalar", "Deinstallieren", "Desinstalar", "Désinstaller", "Kaldır", "Odinstaluj"),
    "uninstall_confirm": ("Disinstallare %1$s?", "Uninstall %1$s?", "¿Desinstalar %1$s?", "%1$s deinstallieren?", "Desinstalar %1$s?", "Désinstaller %1$s ?", "%1$s kaldırılsın mı?", "Odinstalować %1$s?"),
    "uninstall_sub": ("L'app e i suoi dati vengono tolti dall'auto. Puoi reinstallarla dallo store quando vuoi.", "The app and its data are removed from the car. You can reinstall it from the store whenever you like.", "La app y sus datos se eliminan del coche. Puedes reinstalarla desde la tienda cuando quieras.", "Die App und ihre Daten werden aus dem Auto entfernt. Du kannst sie jederzeit über den Store neu installieren.", "A app e os seus dados são removidos do carro. Podes reinstalá-la a partir da loja quando quiseres.", "L'appli et ses données sont supprimées de la voiture. Vous pouvez la réinstaller depuis la boutique quand vous voulez.", "Uygulama ve verileri araçtan silinir. İstediğiniz zaman mağazadan yeniden yükleyebilirsiniz.", "Aplikacja i jej dane zostaną usunięte z samochodu. Możesz ją ponownie zainstalować ze sklepu w dowolnej chwili."),
    "uninstalling": ("Disinstallazione…", "Uninstalling…", "Desinstalando…", "Wird deinstalliert…", "A desinstalar…", "Désinstallation…", "Kaldırılıyor…", "Odinstalowywanie…"),
    "uninstall_failed": ("Disinstallazione non riuscita", "Uninstall failed", "La desinstalación falló", "Deinstallation fehlgeschlagen", "A desinstalação falhou", "Échec de la désinstallation", "Kaldırma başarısız", "Odinstalowanie nie powiodło się"),
    "cancel": ("Annulla", "Cancel", "Cancelar", "Abbrechen", "Cancelar", "Annuler", "İptal", "Anuluj"),
    "cached_at": ("Catalogo delle %1$s", "Catalog from %1$s", "Catálogo de las %1$s", "Katalog von %1$s", "Catálogo das %1$s", "Catalogue de %1$s", "%1$s kataloğu", "Katalog z %1$s"),
    "error_code": ("Codice: %1$s", "Code: %1$s", "Código: %1$s", "Code: %1$s", "Código: %1$s", "Code : %1$s", "Kod: %1$s", "Kod: %1$s"),
    # 0.3.3: log, invio al ponte e controllo funzioni (ordine: it, en, es, de, pt, fr, tr, pl)
    "diag_section": ("Log e controlli", "Logs and checks", "Registros y comprobaciones", "Protokolle und Prüfungen", "Registos e verificações", "Journaux et contrôles", "Kayıtlar ve kontroller", "Logi i testy"),
    "log_auto": ("Invio automatico dei log", "Send logs automatically", "Enviar registros automáticamente", "Protokolle automatisch senden", "Enviar registos automaticamente", "Envoyer les journaux automatiquement", "Kayıtları otomatik gönder", "Wysyłaj logi automatycznie"),
    "on": ("Acceso", "On", "Activado", "Ein", "Ligado", "Activé", "Açık", "Wł."),
    "off": ("Spento", "Off", "Desactivado", "Aus", "Desligado", "Désactivé", "Kapalı", "Wył."),
    "send_log": ("Invia log", "Send log", "Enviar registro", "Protokoll senden", "Enviar registo", "Envoyer le journal", "Kaydı gönder", "Wyślij log"),
    "log_sent": ("Log inviato", "Log sent", "Registro enviado", "Protokoll gesendet", "Registo enviado", "Journal envoyé", "Kayıt gönderildi", "Log wysłany"),
    "log_queued": ("Log in coda: parte appena c'è rete", "Log queued: it will be sent when the network is back", "Registro en cola: se enviará cuando vuelva la red", "Protokoll in der Warteschlange: wird gesendet, sobald das Netz da ist", "Registo em fila: será enviado quando a rede voltar", "Journal en attente : il partira dès que le réseau revient", "Kayıt sırada: ağ gelince gönderilecek", "Log w kolejce: zostanie wysłany, gdy wróci sieć"),
    "log_not_configured": ("Invio dei log non disponibile in questa versione", "Log sending isn't available in this version", "El envío de registros no está disponible en esta versión", "Protokollversand in dieser Version nicht verfügbar", "O envio de registos não está disponível nesta versão", "L'envoi des journaux n'est pas disponible dans cette version", "Bu sürümde kayıt gönderme yok", "Wysyłanie logów niedostępne w tej wersji"),
    "log_failed": ("Invio non riuscito", "Sending failed", "El envío falló", "Senden fehlgeschlagen", "O envio falhou", "Échec de l'envoi", "Gönderilemedi", "Wysyłanie nie powiodło się"),
    "log_busy": ("Invio già in corso", "Already sending", "Envío ya en curso", "Senden läuft bereits", "Envio já em curso", "Envoi déjà en cours", "Gönderim zaten sürüyor", "Wysyłanie już trwa"),
    "check_run": ("Controllo funzioni", "Function check", "Comprobar funciones", "Funktionsprüfung", "Verificar funções", "Contrôle des fonctions", "İşlev kontrolü", "Test funkcji"),
    "check_running": ("Controllo in corso…", "Checking…", "Comprobando…", "Wird geprüft…", "A verificar…", "Contrôle en cours…", "Kontrol ediliyor…", "Sprawdzanie…"),
    "chk_close": ("Tasto X per chiudere", "X button to close", "Botón X para cerrar", "X-Taste zum Schließen", "Botão X para fechar", "Bouton X pour fermer", "Kapatma için X düğmesi", "Przycisk X do zamykania"),
    "chk_return": ("Ritorno all'app di prima", "Back to the previous app", "Volver a la app anterior", "Zurück zur vorherigen App", "Voltar à app anterior", "Retour à l'appli précédente", "Önceki uygulamaya dönüş", "Powrót do poprzedniej aplikacji"),
    "chk_theme": ("Tema giorno/notte", "Day/night theme", "Tema día/noche", "Tag-/Nacht-Design", "Tema dia/noite", "Thème jour/nuit", "Gündüz/gece teması", "Motyw dzień/noc"),
    "chk_webview": ("Pezzi della WebView per MG4 Browser", "WebView pieces for MG4 Browser", "Partes de WebView para MG4 Browser", "WebView-Teile für MG4 Browser", "Partes da WebView para o MG4 Browser", "Morceaux de WebView pour MG4 Browser", "MG4 Browser için WebView parçaları", "Części WebView dla MG4 Browser"),
    "chk_log": ("Invio dei log", "Log sending", "Envío de registros", "Protokollversand", "Envio de registos", "Envoi des journaux", "Kayıt gönderimi", "Wysyłanie logów"),
    "chk_na": ("non disponibile su questa auto", "not available on this car", "no disponible en este coche", "in diesem Auto nicht verfügbar", "não disponível neste carro", "non disponible sur cette voiture", "bu araçta yok", "niedostępne w tym samochodzie"),
    "store_new": ("Nuova versione dello Store", "New version of the Store", "Nueva versión de la tienda", "Neue Store-Version", "Nova versão da loja", "Nouvelle version de la boutique", "Mağazanın yeni sürümü", "Nowa wersja sklepu"),
}


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    for i, lang in enumerate(LANGS):
        for folder in (["values-" + lang] + (["values"] if lang == "en" else [])):
            d = os.path.join(root, "app", "res", folder)
            os.makedirs(d, exist_ok=True)
            with open(os.path.join(d, "strings.xml"), "w", encoding="utf-8") as f:
                f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- generato da tools/i18n.py -->\n<resources>\n')
                for k, v in S.items():
                    assert len(v) == 8, k
                    t = escape(v[i]).replace("'", "\\'").replace('"', '\\"')
                    f.write('    <string name="%s" formatted="%s">%s</string>\n' % (k, "true" if "%1$" in v[i] else "false", t))
                f.write("</resources>\n")
    print("testi generati:", len(S), "voci x", len(LANGS), "lingue")


if __name__ == "__main__":
    main()
