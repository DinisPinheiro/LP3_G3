# API de estacionamento (Parking4Hotel)

Endereço base: `https://services.inapa.com/parking4hotel/api/` · Autenticação: BasicAuth · Formato: JSON.
Coleção Bruno nesta pasta. Escolher o ambiente `inapa` e preencher `api_user` e `api_password` (secretas, não vão para o git).

## Pedidos (testados a 01/01/2027)

| Pedido | Sucesso | Resposta |
|---|---|---|
| `GET park/` | 200 | `Status`, `Parking[]`: `GroupId`, `ParkingSpot`, `Price`, `Indoor`, `Occupied` |
| `GET ticket/` | 200 | `Status`, `Tickets[]`: `Id`, `GroupId`, `ClientId`, `LicencePlate`, `StartDate`, `EndDate`, `ParkingSpot`, `Active` |
| `POST ticket/` | 201 | `Status`, `TicketId`, `TicketQR` |
| `GET ticket/{id}` | 200 | `Status`, `TicketInfo[]` (**sem `Id` nem `LicencePlate`**), `TicketQR` |
| `PUT ticket/{id}` | 200 ou 202 (confirmar no Bruno) | `Status` |
| `DELETE ticket/{id}` | 202 | `Status` |

Corpo do POST e do PUT: `ClientId`, `LicencePlate`, `StartDate`, `EndDate`, `ParkingSpot`, `Active`.
`TicketQR` é uma imagem BMP em base64 (`data:image/bmp;base64,...`).

## Erros

| Código | Quando | Corpo |
|---|---|---|
| 401 | credenciais erradas | |
| 406 | ID que não existe | `"InvalidIdentification"` |
| 406 | apagar um ticket já inutilizado | `{"Message": "Ticket cannot be deleted"}` |

## Lugares e valor

10 lugares, todos a 9,99 por noite: P01 a P05 interiores, P06 a P10 exteriores.

## Regras

- `Occupied` em `GET park/` só vale para a data e hora atuais. Para datas futuras usar `GET ticket/`, só tickets ativos, e ver se as datas se sobrepõem.
- Localmente só se guarda o ticket ID (`Reserva.TicketEstacionamento`).
- As datas vêm sem fuso e são tratadas como hora de Lisboa.
- Para inutilizar um ticket (cancelamento ou check-out): `PUT` com `Active: false`. Para apagar a reserva: `DELETE`, que falha se o ticket já foi inutilizado.
- A matrícula só se obtém em `GET ticket/`, por isso a consulta da reserva faz os dois GET.
