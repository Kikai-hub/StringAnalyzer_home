import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class StringAnalyzer {

    // ШАГ 1. Создаем три потокобезопасные блокирующие очереди с максимальным размером 100.
    // Это ограничение спасает от переполнения памяти. Если очередь заполнится,
    // генератор (производитель) просто заснет, пока анализаторы не разберут текущие строки.
    private static final BlockingQueue<String> queueA = new ArrayBlockingQueue<>(100);
    private static final BlockingQueue<String> queueB = new ArrayBlockingQueue<>(100);
    private static final BlockingQueue<String> queueC = new ArrayBlockingQueue<>(100);

    // Храним текущие рекорды для каждого символа (AtomicInteger нужен для безопасной работы в потоках).
    private static final AtomicInteger maxCountA = new AtomicInteger(0);
    private static final AtomicReference<String> bestStringA = new AtomicReference<>("");

    private static final AtomicInteger maxCountB = new AtomicInteger(0);
    private static final AtomicReference<String> bestStringB = new AtomicReference<>("");

    private static final AtomicInteger maxCountC = new AtomicInteger(0);
    private static final AtomicReference<String> bestStringC = new AtomicReference<>("");

    // ШАГ 2. Заданный в условии метод генерации (мы его не трогаем).
    public static String generateText(String letters, int length) {
        Random random = new Random();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append(letters.charAt(random.nextInt(letters.length())));
        }
        return text.toString();
    }

    // ШАГ 3. Вспомогательный метод для безопасного подсчета символов.
    private static int countChar(String text, char target) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }

    public static void main(String[] args) throws InterruptedException {

        // ШАГ 4. Создаем поток-генератор (производитель).
        Thread producer = new Thread(() -> {
            try {
                for (int i = 0; i < 10000; i++) {
                    String text = generateText("abc", 100000);
                    // Кладем одну и ту же строку В ТРИ очереди одновременно.
                    // Метод .put() блокирует поток, если очередь заполнена (защита от памяти).
                    queueA.put(text);
                    queueB.put(text);
                    queueC.put(text);
                }
                // "Яд" (Poison pill). Когда цикл закончится, кладем в очереди стоп-сигналы.
                // Это скажет анализаторам, что строк больше не будет, пора выходить из цикла.
                queueA.put("POISON");
                queueB.put("POISON");
                queueC.put("POISON");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        // ШАГ 5. Запускаем три потока-потребителя (анализатора).
        // Каждый отвечает только за свою букву и берет данные только из своей очереди.
        Thread consumerA = new Thread(() -> processQueue(queueA, 'a', maxCountA, bestStringA));
        Thread consumerB = new Thread(() -> processQueue(queueB, 'b', maxCountB, bestStringB));
        Thread consumerC = new Thread(() -> processQueue(queueC, 'c', maxCountC, bestStringC));

        // Запускаем всё
        long startTime = System.currentTimeMillis();
        producer.start();
        consumerA.start();
        consumerB.start();
        consumerC.start();

        // Ждем, пока все потоки закончат работу
        producer.join();
        consumerA.join();
        consumerB.join();
        consumerC.join();
        long endTime = System.currentTimeMillis();

        // ШАГ 6. Выводим результат
        System.out.println("==== Результаты работы программы ====");
        System.out.println("Общее время выполнения: " + (endTime - startTime) + " мс");
        System.out.println("Максимум символов 'a': " + maxCountA.get() + " (пример строки: " + bestStringA.get().substring(0, Math.min(30, bestStringA.get().length())) + "...)");
        System.out.println("Максимум символов 'b': " + maxCountB.get() + " (пример строки: " + bestStringB.get().substring(0, Math.min(30, bestStringB.get().length())) + "...)");
        System.out.println("Максимум символов 'c': " + maxCountC.get() + " (пример строки: " + bestStringC.get().substring(0, Math.min(30, bestStringC.get().length())) + "...)");
    }

    // ШАГ 7. Общая логика работы каждого анализатора.
    private static void processQueue(BlockingQueue<String> queue, char target, AtomicInteger maxCount, AtomicReference<String> bestString) {
        try {
            while (true) {
                // .take() - поток засыпает здесь, пока в очереди не появится элемент.
                // Это безопаснее, чем активный опрос.
                String text = queue.take();

                // Если поймали "яд" - завершаем цикл и поток.
                if ("POISON".equals(text)) {
                    break;
                }

                // Подсчитываем количество искомого символа в строке
                int currentCount = countChar(text, target);

                // Если это новый рекорд, обновляем данные.
                // Блок synchronized нужен, чтобы два потока случайно не начали писать в одну переменную одновременно.
                // Здесь мы синхронизируемся по объекту bestString (как по замку).
                synchronized (bestString) {
                    if (currentCount > maxCount.get()) {
                        maxCount.set(currentCount);
                        bestString.set(text); // Запоминаем саму строку-рекордсмена
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
