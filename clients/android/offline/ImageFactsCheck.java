package cn.moon.pet;
public class ImageFactsCheck {
    public static void main(String[] args){
        ImageFacts f=new ImageFacts("这个叫什么");
        for(int i=0;i<15;i++)f.offer("一般资料"+i,true);
        f.offer("纸船灯笼的专属名字是「星舟」",false);
        f.offer("密码：测试",true);
        f.offer("无关信息",false);
        String s=f.result();
        if(!s.startsWith("• 纸船")||s.contains("密码")||s.contains("无关")||s.lines().count()!=5)throw new AssertionError();
        System.out.println("ImageFacts: alias without lexical match, budget and filtering PASS");
    }
}
