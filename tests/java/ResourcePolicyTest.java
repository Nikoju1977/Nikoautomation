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
  System.out.println("ResourcePolicy: 9 cases PASS");
 }
 static void check(int expected,long mem,boolean low,int bat,boolean charging,int thermal,int cores,long size){int actual=ResourcePolicy.decide(mem,low,bat,charging,thermal,cores,size).threads;if(actual!=expected)throw new AssertionError(expected+" != "+actual);}
}
