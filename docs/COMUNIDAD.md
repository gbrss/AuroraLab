# Comunidad de AuroraLab

Plan acordado el 25 de diciembre de 2026. **Todavía no se construye**: queda para más adelante.

La idea central: todo lo que se descarga se puede abrir, escuchar y transformar. Cada sonido puede ser el comienzo de otro.

## Cómo se vive

- **Descubrir**: destacados, lo nuevo y lo más usado, por máquina o por tipo.
- **Probar sin descargar**: un preset suena con el patrón de quien lo prueba. Las canciones las toca el motor de la app, sin guardar audio en el servidor.
- **Quedárselo**: un toque y aparece junto a los propios, con el nombre de quien lo hizo.
- **Transformarlo**: al publicarlo cambiado queda como "basado en…", y el original muestra sus versiones.
- **Compartirlo**: cada aporte tiene su página en kadmiel.cl, con imagen para WhatsApp. Se escucha en el navegador y se abre en la app.

## Qué se comparte

- Presets, patrones y canciones.
- Skins: colores, fondos y estilo de perillas. Una skin con textos ilegibles no se puede publicar.
- Efectos: primero cadenas con los efectos actuales; más adelante, efectos armados con bloques.
- Las mejoras con código van por GitHub. La app nunca descarga código de otras personas.

## Remixes

- **Remix libre** de cualquier canción, con crédito automático.
- **Convocatoria**: un productor publica un tema con fecha de cierre, recibe remixes y elige sus favoritos.

## Colaboraciones

- Sala privada para hasta cuatro personas, con invitación por enlace.
- Cada persona trabaja en su máquina y los cambios se juntan solos. Si dos cambian la misma, quedan ambas versiones y eligen.
- Historial de cambios con vuelta atrás, y créditos de cada parte al publicar.
- Notas cortas en una máquina o un compás, solo entre invitados.

## Decisiones

| Tema | Acuerdo |
| --- | --- |
| Cuenta | Explorar y descargar sin cuenta. Google solo para publicar, dar me gusta, reportar y colaborar |
| Revisión | Todo se aprueba antes de publicarse. Con tres aportes aprobados se publica directo; un reporte devuelve a revisión |
| Canciones | Solo originales o de dominio público |
| Licencia | CC BY. En canciones se puede elegir además "sin uso comercial" (CC BY-NC) |
| Mensajes | Sin comentarios ni mensajes, salvo las notas de una sala |
| Dinero | Todo gratis. La app registra créditos, no reparte regalías |
| Privacidad | Se guarda un identificador y un apodo. Política publicada, y botón para borrar la cuenta y lo subido |

## Técnica

- Cloudflare: Worker, D1 y R2, con panel de revisión en kadmiel.cl.
- Inicio de sesión en el navegador del sistema, igual en Android, Windows y Linux.
- El servidor revisa formato, tamaño y duplicados.
- Cada aporte guarda la versión del motor con que se hizo, para que no cambie de sonido.

## Orden

1. Skins, explorar y descargar, con contenido inicial: unos 40 presets, 8 skins y 6 canciones originales.
2. Cuenta de Google, publicar y remixes.
3. Salas de colaboración.
4. Convocatorias de remix y reto semanal.
5. Efectos por bloques, pistas de audio y modo para tocar en vivo.

Antes de programar: vista previa de cinco pantallas (Comunidad, un aporte, publicar, sala y convocatoria). Antes de recibir aportes: sonido de las máquinas revisado y definitivo.
