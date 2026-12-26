# CronosMC-AuctionHouse

Plugin Paper/Spigot per una casa d’aste configurabile su Minecraft.

## Funzioni

- Lista di oggetti tramite `/ah sell <prezzo>`
- GUI paginata con `/ah`
- Acquisto con Vault/Economy
- Annullo aste con click destro sulle proprie inserzioni
- Scadenza configurabile e persistenza su file
- Reload tramite `/ah reload`

## Comandi

| Comando | Permesso | Descrizione |
| --- | --- | --- |
| `/ah` | `auctionhouse.use` | Apre la casa d’aste |
| `/ah sell <prezzo>` | `auctionhouse.sell` | Mette all’asta l’oggetto in mano |
| `/ah reload` | `auctionhouse.admin` | Ricarica la configurazione |

Gli alias disponibili sono `auctionhouse` e `aste`.

## Requisiti

- Java 21
- Paper/Spigot 1.21+
- Vault con un plugin economy per gli acquisti

## Build

```bash
mvn clean package
```
