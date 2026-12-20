package cn.tyutlink.app;

import java.util.*;

// Array supplies IPv4 split routes using either a prefix or a dotted mask.
// Produce non-overlapping CIDRs, including on Android releases before excludeRoute.
final class Routes {
  static final long MASK = 0xffffffffL;
  final long first, last;
  final int prefix;
  private Routes(long address,int prefix){
    if(prefix<0||prefix>32)throw new IllegalArgumentException();
    this.prefix=prefix;
    long host=MASK>>>prefix;
    first=address&~host;
    last=first|host;
  }
  static long ip(String value){
    String[] octets=value.split("\\.",-1);
    if(octets.length!=4)throw new IllegalArgumentException();
    long addr=0;
    for(String octet:octets){
      if(!octet.matches("[0-9]{1,3}")||Integer.parseInt(octet)>255)throw new IllegalArgumentException();
      addr=(addr<<8)+Integer.parseInt(octet);
    }
    return addr;
  }
  static int bits(String mask){
    if(!mask.contains("."))return Integer.parseInt(mask);
    long n=ip(mask);
    int ones=Long.bitCount(n);
    if((MASK>>>ones)!=(MASK^n))throw new IllegalArgumentException();
    return ones;
  }
  static Routes parse(String value){
    int sep=value.indexOf('/');
    return sep<0?new Routes(ip(value),32):new Routes(ip(value.substring(0,sep)),bits(value.substring(sep+1)));
  }
  String network(){
    return (first>>>24)+"."+((first>>>16)&255)+"."+((first>>>8)&255)+"."+(first&255);
  }
  void exclude(Routes block,List<Routes> output){
    if(block.last<first||block.first>last){output.add(this);return;}
    if(block.first<=first&&block.last>=last)return;
    new Routes(first,prefix+1).exclude(block,output);
    new Routes(last,prefix+1).exclude(block,output);
  }
  static List<Routes> build(List<String> includes,List<String> excludes,List<String> dns){
    List<Routes> routes=new ArrayList<>();
    if(includes.isEmpty())routes.add(parse("0.0.0.0/0"));
    for(String entry:includes)routes.add(parse(entry));
    for(String server:dns)routes.add(parse(server));
    routes.sort(Comparator.comparingLong((Routes r)->r.first).thenComparingInt(r->r.prefix));
    List<Routes> merged=new ArrayList<>();
    for(Routes route:routes)
      if(merged.isEmpty()||merged.get(merged.size()-1).last<route.last)merged.add(route);
    for(String entry:excludes){
      Routes block=parse(entry);
      List<Routes> result=new ArrayList<>();
      for(Routes r:merged)r.exclude(block,result);
      merged=result;
    }
    if(merged.isEmpty())throw new IllegalArgumentException();
    return merged;
  }
}
