package cn.tyutlink.app;
import java.util.*;
public class RoutesTest {
  public static void main(String[] args){
    List<String> none=List.of();
    var full=Routes.build(none,none,none);
    if(full.size()!=1||full.get(0).prefix!=0)throw new AssertionError();
    var part=Routes.build(List.of("10.2.0.4/255.255.0.0","10.2.1.0/24"),List.of("10.2.128.0/17"),List.of("192.168.1.1"));
    if(part.size()!=2||!part.get(0).network().equals("10.2.0.0")||part.get(0).prefix!=17||part.get(1).prefix!=32)throw new AssertionError();
    var split=Routes.build(none,List.of("192.168.200.100/32"),none);
    if(split.size()!=32)throw new AssertionError();
    for(String value:List.of("1.1.1.1/33","256.0.0.1","10.1.2.3/255.0.255.0","invalid")){
      try{Routes.parse(value);throw new AssertionError();}catch(IllegalArgumentException expected){}
    }
  }
}
