package fr.studioniko.automation;
public class ResourcePolicyTest {
 public static void main(String[] args){
  check(0,512,false,80,false,0,8,491);
  check(0,4000,true,80,false,0,8,491);
  check(0,4000,false,10,false,0,8,491);
  check(0,4000,false,80,true,4,8,491);
  check(1,4000,false,20,false,0,8,491);
  check(1,4000,false,90,false,2,8,491);
  check(3,4000,false,90,false,0,8,491);
  check(1,4000,false,90,false,0,2,491);
  check(0,1300,false,90,false,0,8,1120);
  check(0,1002,false,90,false,0,8,491);
  check(1,1003,false,90,false,0,8,491);
  check(1,1799,false,90,false,0,8,491);
  check(3,1800,false,90,false,0,8,491);
  check(3,4000,false,10,true,0,8,491);
  check(1,4000,false,90,false,3,8,491);
  for(int initial=0;initial<=3;initial++)for(int current=0;current<=3;current++){
   int result=ResourcePolicy.stageThreads(initial,current);
   if(result!=Math.min(initial,current))throw new AssertionError("stage thread cap");
  }
  if(ResourcePolicy.modelMiB(1)!=1||ResourcePolicy.modelMiB(1048576)!=1||ResourcePolicy.modelMiB(1048577)!=2||ResourcePolicy.modelMiB(Long.MAX_VALUE)!=8796093022208L)throw new AssertionError("GGUF size rounding");
  try{ResourcePolicy.modelMiB(0);throw new AssertionError("empty model accepted");}catch(IllegalArgumentException expected){}
  System.out.println("ResourcePolicy: 15 resource cases, 16 stage budgets and 5 size cases PASS");
 }
 static void check(int expected,long mem,boolean low,int bat,boolean charging,int thermal,int cores,long size){int actual=ResourcePolicy.decide(mem,low,bat,charging,thermal,cores,size).threads;if(actual!=expected)throw new AssertionError(expected+" != "+actual);}
}
