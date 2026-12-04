package com.example.duodefiguras;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.SurfaceView;
import java.util.Random;

public class GameView extends SurfaceView implements Runnable {

    private Thread gameThread;
    private volatile boolean playing = false;
    private boolean inicializado = false;

    private enum GameState {
        START,
        COUNTDOWN,
        PLAYING,
        GAMEOVER
    }
    private GameState gameState = GameState.START;
    private long countdownStartTime;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();

    // Estado de la partida
    private int score = 100;
    private int intentos = 3;
    private int impactFlashFrames = 0;

    // 2 bloques inferiores controlados por el jugador
    private float duoX;
    private float playerY;
    private float playerSize;
    private float gap;
    private float duoWidth;

    // 3 bloques superiores: amarillo (lento/-5), morado (medio/-10), naranja (rápido/-15)
    private final float[] fallingX = new float[3];
    private final float[] fallingY = new float[3];
    private final float[] fallingSpeed = {12f, 15f, 18f};
    private final int[] fallingPenalty = {5, 10, 15};
    private final int[] fallingColors = {
            Color.YELLOW,               // Amarillo
            Color.rgb(156, 39, 176),    // Morado
            Color.rgb(255, 152, 0)      // Naranja
    };
    private float fallingSize;

    // Cajas de colisión (AABB)
    private final RectF rectIzq = new RectF();
    private final RectF rectDer = new RectF();
    private final RectF rectCae = new RectF();

    public GameView(Context context) {
        super(context);
    }

    // Estado inicial del juego
    private void inicializarJuego() {
        float w = getWidth();
        float h = getHeight();

        playerSize = w * 0.13f;
        fallingSize = w * 0.11f;
        gap = fallingSize * 1.8f; // Espacio libre entre los dos bloques para poder esquivar
        duoWidth = (playerSize * 2f) + gap;

        duoX = (w - duoWidth) / 2f;
        playerY = h - playerSize - (h * 0.10f);

        for (int i = 0; i < 3; i++) {
            fallingX[i] = random.nextFloat() * (w - fallingSize);
            // Alturas escalonadas para evitar que caigan en pared simultánea
            fallingY[i] = -fallingSize - (i * h * 0.35f);
        }

        score = 100;
        intentos = 3;
        impactFlashFrames = 0;
    }

    @Override
    public void run() {
        while (playing) {
            update();
            draw();
            control();
        }
    }

    private synchronized void update() {
        if (getWidth() == 0 || getHeight() == 0) return;

        if (!inicializado) {
            inicializarJuego();
            inicializado = true;
        }

        if (gameState != GameState.PLAYING) return;

        float w = getWidth();
        float h = getHeight();

        // Actualizar hitboxes de los 2 bloques inferiores
        rectIzq.set(duoX, playerY, duoX + playerSize, playerY + playerSize);
        rectDer.set(duoX + playerSize + gap, playerY, duoX + duoWidth, playerY + playerSize);

        // Mover los 3 bloques superiores y verificar colisiones / borde inferior
        for (int i = 0; i < 3; i++) {
            fallingY[i] += fallingSpeed[i];

            rectCae.set(
                    fallingX[i],
                    fallingY[i],
                    fallingX[i] + fallingSize,
                    fallingY[i] + fallingSize
            );

            // Colisión contra cualquiera de los 2 bloques inferiores
            if (RectF.intersects(rectCae, rectIzq) || RectF.intersects(rectCae, rectDer)) {
                score = Math.max(0, score - fallingPenalty[i]);
                intentos--;
                impactFlashFrames = 6; // Destello rojo breve al chocar
                reiniciarBloqueSuperior(i, w);

                if (intentos <= 0) {
                    gameState = GameState.GAMEOVER;
                    return;
                }
            } else if (fallingY[i] > h) {
                // Borde inferior superado sin impacto: suma +10 y recicla arriba
                score += 10;
                reiniciarBloqueSuperior(i, w);
            }
        }
    }

    private void reiniciarBloqueSuperior(int index, float screenW) {
        fallingY[index] = -fallingSize - random.nextFloat() * 300f;
        fallingX[index] = random.nextFloat() * (screenW - fallingSize);
    }

    private synchronized void draw() {
        if (!getHolder().getSurface().isValid() || !inicializado) return;

        Canvas canvas = getHolder().lockCanvas();
        if (canvas == null) return;

        float w = getWidth();
        float h = getHeight();

        // 1. Fondo (con destello rojo breve cuando ocurre un impacto)
        if (impactFlashFrames > 0) {
            canvas.drawColor(Color.rgb(90, 20, 25));
            impactFlashFrames--;
        } else {
            canvas.drawColor(Color.rgb(18, 22, 32));
        }

        if (gameState == GameState.START) {
            // PANTALLA DE INICIO
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(90f);
            canvas.drawText("Duo de Figuras", w / 2f, h * 0.3f, paint);

            // Botón JUGAR
            float btnWidth = 350f;
            float btnHeight = 140f;
            float btnLeft = (w - btnWidth) / 2f;
            float btnTop = h * 0.5f;
            RectF playButton = new RectF(btnLeft, btnTop, btnLeft + btnWidth, btnTop + btnHeight);

            paint.setColor(Color.CYAN);
            canvas.drawRoundRect(playButton, 20f, 20f, paint);

            paint.setColor(Color.BLACK);
            paint.setTextSize(60f);
            // Centrar texto en el botón
            canvas.drawText("JUGAR", w / 2f, btnTop + (btnHeight / 2f) + 20f, paint);
            paint.setTextAlign(Paint.Align.LEFT);

        } else {
            // ESTAMOS EN COUNTDOWN, PLAYING O GAMEOVER
            // 2. Dibujar los 2 bloques inferiores
            paint.setColor(Color.CYAN);
            canvas.drawRect(duoX, playerY, duoX + playerSize, playerY + playerSize, paint);
            canvas.drawRect(duoX + playerSize + gap, playerY, duoX + duoWidth, playerY + playerSize, paint);

            // 3. Dibujar los 3 bloques superiores (amarillo, morado, naranja)
            for (int i = 0; i < 3; i++) {
                paint.setColor(fallingColors[i]);
                canvas.drawRect(
                        fallingX[i],
                        fallingY[i],
                        fallingX[i] + fallingSize,
                        fallingY[i] + fallingSize,
                        paint
                );
            }

            // 4. HUD superior (Puntos e Intentos)
            paint.setTextSize(54f);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Puntos: " + score, 45f, 110f, paint);

            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setColor(intentos == 1 ? Color.RED : Color.WHITE);
            canvas.drawText("Intentos: " + intentos, w - 45f, 110f, paint);
            paint.setTextAlign(Paint.Align.LEFT);

            // 5. Cuenta regresiva
            if (gameState == GameState.COUNTDOWN) {
                long elapsed = System.currentTimeMillis() - countdownStartTime;
                int secondsLeft = 3 - (int) (elapsed / 1000);
                if (secondsLeft <= 0) {
                    gameState = GameState.PLAYING;
                } else {
                    paint.setColor(Color.argb(150, 0, 0, 0));
                    canvas.drawRect(0, 0, w, h, paint);

                    paint.setColor(Color.WHITE);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTextSize(250f);
                    canvas.drawText(String.valueOf(secondsLeft), w / 2f, h / 2f + 80f, paint);
                    paint.setTextAlign(Paint.Align.LEFT);
                }
            }

            // 6. Pantalla de fin de partida
            if (gameState == GameState.GAMEOVER) {
                paint.setColor(Color.argb(195, 0, 0, 0));
                canvas.drawRect(0, 0, w, h, paint);

                paint.setTextAlign(Paint.Align.CENTER);
                paint.setColor(Color.RED);
                paint.setTextSize(88f);
                canvas.drawText("GAME OVER", w / 2f, h / 2f - 45f, paint);

                paint.setColor(Color.WHITE);
                paint.setTextSize(52f);
                canvas.drawText("Puntaje final: " + score, w / 2f, h / 2f + 45f, paint);

                paint.setColor(Color.LTGRAY);
                paint.setTextSize(42f);
                canvas.drawText("Toca para reiniciar", w / 2f, h / 2f + 125f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }

        getHolder().unlockCanvasAndPost(canvas);
    }

    private void control() {
        try {
            Thread.sleep(16); // ~60 FPS
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public synchronized boolean onTouchEvent(MotionEvent event) {
        if (!inicializado) return true;

        int action = event.getAction();
        float w = getWidth();
        float h = getHeight();

        if (gameState == GameState.START) {
            if (action == MotionEvent.ACTION_DOWN) {
                float btnWidth = 350f;
                float btnHeight = 140f;
                float btnLeft = (w - btnWidth) / 2f;
                float btnTop = h * 0.5f;
                RectF playButton = new RectF(btnLeft, btnTop, btnLeft + btnWidth, btnTop + btnHeight);

                if (playButton.contains(event.getX(), event.getY())) {
                    gameState = GameState.COUNTDOWN;
                    countdownStartTime = System.currentTimeMillis();
                }
            }
            return true;
        }

        if (gameState == GameState.GAMEOVER) {
            if (action == MotionEvent.ACTION_DOWN) {
                inicializarJuego();
                gameState = GameState.COUNTDOWN;
                countdownStartTime = System.currentTimeMillis();
            }
            return true;
        }

        // Si está en PLAYING o COUNTDOWN permitimos mover al jugador
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            // Contención en bordes izquierdo y derecho
            float nuevaX = event.getX() - (duoWidth / 2f);
            float maxX = w - duoWidth;
            if (nuevaX < 0f) nuevaX = 0f;
            if (nuevaX > maxX) nuevaX = maxX;
            duoX = nuevaX;
        }
        return true;
    }

    public void pause() {
        playing = false;
        if (gameThread != null) {
            try {
                gameThread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public void resume() {
        playing = true;
        gameThread = new Thread(this);
        gameThread.start();
    }
}