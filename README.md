# Denver-Broncos-Rugby-Database

so to get the DBConnection.java file to work
you have to create a file called db.properties
and put this in there

url=jdbc:mysql://localhost:3306/rugby_club?useSSL=false&allowPublicKeyRetrieval=true
user=root
password= YOUR_PASSWORD

obviously this assume you are also using user=root and port 3306 but since those are default
in MySQL workbench it will probably work. This file is in the .gitignore since it obviously will have
different passwords since we are all currently using local instance.