import java.lang.annotation.*;
import java.lang.reflect.Method;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@interface RunMe {
    int times() default 1;
}

public class AnnotationDemo {

    @RunMe(times = 2)
    public void sayHello() {
        System.out.println("Hello, Spring!");
    }

    public void ignored() {
        System.out.println("I am not annotated");
    }

    public static void main(String[] args) throws Exception {
        AnnotationDemo demo = new AnnotationDemo();

        for (Method m : AnnotationDemo.class.getDeclaredMethods()) {
            if (m.isAnnotationPresent(RunMe.class)) {
                int times = m.getAnnotation(RunMe.class).times();
                for (int i = 0; i < times; i++) {
                    m.invoke(demo);
                }
            }
        }
    }
}