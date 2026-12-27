# Integración con Home Assistant (y automatizaciones Android TV)

Medusa expone deep links locales bajo el esquema `medusa://`. No abre puertos
en la TV, no requiere permisos adicionales ni depende de Home Assistant: sirve
igualmente desde Home Assistant (`androidtv.adb_command`), Tasker, lanzadores
Android TV o accesos directos.

## Seguridad y privacidad

- Todos los deep links operan **exclusivamente** sobre la sesión de Jellyfin ya
  autenticada en esa TV (respetan las restricciones de biblioteca de esa cuenta).
- Nunca aceptan `serverUrl`, tokens ni `userId` por intent; cualquier parámetro
  desconocido se ignora.
- Validación estricta: `itemId` solo admite `[A-Za-z0-9_-]` (máx. 80
  caracteres), `tags` admite hasta 6 etiquetas (40 caracteres c/u) y `q` hasta
  80 caracteres sin caracteres de control.

## Deep links soportados

| URI | Acción en Medusa |
|---|---|
| `medusa://player/<itemId>` | Inicia la reproducción del ítem indicado. |
| `medusa://detail/<itemId>` | Abre la ficha de la película/serie (sinopsis, nota, tráiler y botón reproducir). |
| `medusa://discover?format=movies\|series\|all&tags=humor,animales,fantasia&hideWatched=true` | Abre **Descubrir** con el formato y los chips **AND** seleccionados (las etiquetas que no existan en el catálogo se ignoran). |
| `medusa://search?q=Batman` | Abre **Buscar** con la consulta ya escrita. |
| `medusa://resume` | Reanuda el ítem más reciente en curso del usuario local en esa TV. |

## Ejemplo genérico para Home Assistant

Sustituye `<ANDROID_TV_ENTITY>` por la entidad de tu Android TV. La validación
con expresión regular y las comillas simples evitan inyección de shell al pasar
la URI por ADB:

```yaml
script:
  medusa_abrir_uri:
    alias: "Medusa: abrir deep link"
    fields:
      uri:
        required: true
        selector:
          text:
    sequence:
      - condition: template
        value_template: >-
          {{ uri is string and uri | regex_match('^medusa://[A-Za-z0-9_./?&=,%+-]+$') }}
      - action: androidtv.adb_command
        target:
          entity_id: <ANDROID_TV_ENTITY>
        data:
          command: >-
            input keyevent KEYCODE_WAKEUP; am start -a android.intent.action.VIEW -d '{{ uri }}' -p tv.medusa.app
```

> Si además consultas tu biblioteca desde Home Assistant para resolver IDs por
> voz, sustituye tus valores de `<JELLYFIN_URL>` y `<JELLYFIN_USER_ID>` y
> guarda la cabecera de autorización en `secrets.yaml`.

### Ejemplos rápidos

- **Abrir ficha recomendada:** `medusa://detail/<ITEM_ID>`
- **Explorar películas de humor, animales y fantasía:**
  `medusa://discover?format=movies&tags=humor,animales,fantasia&hideWatched=true`
- **Buscar en TV:** `medusa://search?q=Dune`
- **Continuar viendo:** `medusa://resume`

> **Nota multiusuario:** si tu servidor de Jellyfin tiene varios usuarios, evita
> exponer el token de administrador en clientes de otros usuarios. Para las
> consultas de biblioteca desde Home Assistant usa un `user_id` dedicado o el
> del usuario que tenga sesión abierta en esa TV.
